package com.observe.session;

import com.observe.analysis.model.ParserInfo;
import com.observe.analysis.report.ReportRunner;
import com.observe.session.dto.SessionResponse;
import com.observe.session.dto.SessionSummaryResponse;
import com.observe.session.model.Session;
import com.observe.session.serialization.ReportSerializer;
import com.observe.workspace.FileSlot;
import com.observe.workspace.WorkspaceRepository;
import com.observe.workspace.WorkspaceStore;
import lombok.extern.slf4j.Slf4j;

import java.io.BufferedInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Collectors;

@Slf4j
public class SessionService {

    private final WorkspaceStore workspaceStore;
    private final SessionRepository sessionRepository;
    private final WorkspaceRepository workspaceRepository;
    private final ReportSerializer reportSerializer;

    public SessionService(WorkspaceStore workspaceStore,
                          SessionRepository sessionRepository,
                          WorkspaceRepository workspaceRepository,
                          ReportSerializer reportSerializer) {
        this.workspaceStore = Objects.requireNonNull(workspaceStore, "workspaceStore");
        this.sessionRepository = Objects.requireNonNull(sessionRepository, "sessionRepository");
        this.workspaceRepository = Objects.requireNonNull(workspaceRepository, "workspaceRepository");
        this.reportSerializer = Objects.requireNonNull(reportSerializer, "reportSerializer");
    }

    public Optional<Session> create(String workspaceId) {
        Objects.requireNonNull(workspaceId, "workspaceId");
        return workspaceRepository.createSession(workspaceId);
    }

    public Optional<Session> findByIdAndWorkspaceId(String sessionId, String workspaceId) {
        Objects.requireNonNull(sessionId, "sessionId");
        Objects.requireNonNull(workspaceId, "workspaceId");
        return sessionRepository.findByIdAndWorkspaceId(sessionId, workspaceId);
    }

    /**
     * Deletes a session owned by the given workspace: the database row first,
     * then all filesystem data owned by the session (report file, attachments,
     * session directory).
     *
     * <p>Filesystem cleanup is best-effort: {@code WorkspaceStore.deleteSession}
     * tolerates missing data and logs failures instead of throwing. If cleanup
     * leaves files behind, startup reconciliation repairs the inconsistency
     * (orphaned report files). The record deletion is authoritative regardless.
     *
     * @return false when the session does not exist or belongs to another
     * workspace, in which case nothing (database or filesystem) is touched
     */
    public boolean deleteByIdAndWorkspaceId(String sessionId, String workspaceId) {
        Objects.requireNonNull(sessionId, "sessionId");
        Objects.requireNonNull(workspaceId, "workspaceId");
        if (!sessionRepository.deleteByIdAndWorkspaceId(sessionId, workspaceId)) {
            return false;
        }
        try {
            workspaceStore.deleteSession(sessionId);
        } catch (RuntimeException e) {
            log.warn("Session record deleted but filesystem cleanup failed: sessionId={}", sessionId, e);
        }
        return true;
    }

    public List<SessionSummaryResponse> findAllByWorkspaceId(String workspaceId) {
        return sessionRepository.findByWorkspaceId(workspaceId).stream()
            .map(SessionSummaryResponse::of)
            .collect(Collectors.toList());
    }

    /**
     * Loads the persisted {@link ParserInfo} report file for a session.
     *
     * <p>Ownership is checked by the caller via
     * {@link #findByIdAndWorkspaceId(String, String)} so that a missing session
     * and a missing report map to different error codes.
     *
     * @return empty when the session has no report file yet
     * @throws IOException when the report file exists but cannot be read or parsed
     */
    public Optional<ParserInfo> findReportParserInfo(String sessionId) throws IOException {
        Objects.requireNonNull(sessionId, "sessionId");
        Optional<Path> reportFile = workspaceStore.find(sessionId, FileSlot.REPORT);
        if (reportFile.isEmpty()) {
            return Optional.empty();
        }
        Path path = reportFile.get();
        try (InputStream in = new BufferedInputStream(Files.newInputStream(path))) {
            ReportRunner report = reportSerializer.read(in);
            return Optional.ofNullable(report.parserInfo());
        } catch (IOException e) {
            log.error("Failed to load report: sessionId={}", sessionId, e);
            throw e;
        }
    }

    public UploadResult upload(String workspaceId, String sessionId, InputStream logContent, String filename) {
        Objects.requireNonNull(workspaceId, "workspaceId");
        Objects.requireNonNull(sessionId, "sessionId");
        Objects.requireNonNull(logContent, "logContent");

        if (workspaceRepository.findById(workspaceId).isEmpty()) {
            return new UploadResult.WorkspaceMissing(workspaceId);
        }

        Session session = sessionRepository.findByIdAndWorkspaceId(sessionId, workspaceId).orElse(null);
        if (session == null) {
            return new UploadResult.SessionMissing(sessionId);
        }
        if (!session.isPending() && session.getState() != Session.State.PENDING && session.getState() != Session.State.FAILED) {
            return new UploadResult.NotPending(session.getState());
        }

        // jitwatch parser needs a File, so stage the upload in a system temp
        // file, parse it, and drop the temp file in `finally`.
        Path tempLog = null;
        ParsedSession parsed;
        try {
            tempLog = Files.createTempFile("jit-observ-", ".log");
            Files.copy(logContent, tempLog, StandardCopyOption.REPLACE_EXISTING);
            parsed = SessionFactory.parse(sessionId, session.getName() != null ? session.getName() : filename, tempLog);
        } catch (IOException e) {
            log.error("Failed to stage or read upload [STORAGE_ERROR]: sessionId={}", sessionId, e);
            sessionRepository.update(session.failed());
            return new UploadResult.Failed(sessionId, "Upload read failed");
        } catch (SessionParseException e) {
            // The log itself is unparseable: warn (handled degradation with a
            // useful reason), not error — nothing is broken server-side.
            // The sessionId comes from the MDC; the message carries the
            // sanitised reason via the 422 response, not the log line.
            log.warn("Failed to parse session [INVALID_LOG]: sessionId={}", sessionId, e);
            sessionRepository.update(session.failed());
            return new UploadResult.Failed(sessionId, sanitizedParseReason(e.getMessage(), tempLog, filename));
        } finally {
            if (tempLog != null) {
                try {
                    Files.deleteIfExists(tempLog);
                } catch (IOException ignored) {
                }
            }
        }

        // Serialise the ReportRunner into report.bin inside the session directory.
        Path reportFile;
        long reportSize;
        try {
            reportFile = workspaceStore.save(sessionId, FileSlot.REPORT, reportSerializer, parsed.report());
            reportSize = Files.size(reportFile);
        } catch (IOException e) {
            log.error("Failed to serialise report [STORAGE_ERROR]: sessionId={}", sessionId, e);
            workspaceStore.deleteSession(sessionId);
            sessionRepository.update(session.failed());
            return new UploadResult.Failed(sessionId, "Report serialisation failed");
        }

        // Persist DONE state plus the report path and size. The runner stays on disk.
        String relativePath = workspaceStore.relativePath(sessionId, FileSlot.REPORT);
        Session parsedSession = parsed.session();
        Session toPersist = parsedSession.toBuilder()
            .workspaceId(session.getWorkspaceId())
            .createdAt(session.getCreatedAt() != null ? session.getCreatedAt() : parsedSession.getCreatedAt())
            .loadedAt(session.getLoadedAt())
            .reportPath(relativePath)
            .reportSize(reportSize)
            .build();

        if (sessionRepository.update(toPersist).isEmpty()) {
            workspaceStore.deleteSession(sessionId);
            return new UploadResult.Failed(sessionId, "Session row vanished during parse");
        }

        SessionResponse response = SessionResponse.of(toPersist, parsed.warning(), null);
        log.info("Session processed: sessionId={}, status={}, reportSize={}", sessionId, toPersist.getStatus(), reportSize);
        return new UploadResult.Accepted(response);
    }

    /**
     * Parser failures name the staging temp file, which is a server-internal
     * path and must never reach the API. Swap it for the uploaded filename so
     * the message stays useful without leaking filesystem layout.
     */
    static String sanitizedParseReason(String detail, Path tempLog, String filename) {
        if (detail == null || detail.isBlank()) {
            return "Log could not be parsed";
        }
        if (tempLog != null) {
            String displayName = filename == null || filename.isBlank() ? "uploaded log" : filename;
            detail = detail.replace(tempLog.toString(), displayName);
        }
        return detail;
    }
}
package com.observe.session;

import com.observe.analysis.SessionAnalysis;
import com.observe.analysis.SessionAnalysisResult;
import com.observe.analysis.model.ParserInfo;
import com.observe.exception.SessionParseException;
import com.observe.session.dto.SessionResponse;
import com.observe.session.dto.SessionSummaryResponse;
import com.observe.session.model.Session;
import com.observe.session.repository.SessionRepository;
import com.observe.workspace.file_store.FileSlot;
import com.observe.workspace.file_store.WorkspaceFileStore;
import com.observe.workspace.file_store.serialization.ReportSerializer;
import com.observe.workspace.repository.WorkspaceRepository;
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

    private final WorkspaceFileStore workspaceFileStore;
    private final ReportSerializer reportSerializer;
    private final SessionRepository sessionRepository;
    private final WorkspaceRepository workspaceRepository;

    public SessionService(WorkspaceFileStore workspaceFileStore,
                          ReportSerializer reportSerializer,
                          SessionRepository sessionRepository,
                          WorkspaceRepository workspaceRepository) {
        this.workspaceFileStore = Objects.requireNonNull(workspaceFileStore, "workspaceFileStore");
        this.reportSerializer = Objects.requireNonNull(reportSerializer, "reportSerializer");
        this.sessionRepository = Objects.requireNonNull(sessionRepository, "sessionRepository");
        this.workspaceRepository = Objects.requireNonNull(workspaceRepository, "workspaceRepository");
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

    public boolean deleteByIdAndWorkspaceId(String sessionId, String workspaceId) {
        Objects.requireNonNull(sessionId, "sessionId");
        Objects.requireNonNull(workspaceId, "workspaceId");

        if (!sessionRepository.deleteByIdAndWorkspaceId(sessionId, workspaceId)) return false;

        try {
            workspaceFileStore.deleteSession(sessionId);
        } catch (RuntimeException exception) {
            log.error("Session record deleted but filesystem cleanup failed: sessionId={}", sessionId, exception);
        }

        return true;
    }

    public List<SessionSummaryResponse> findAllByWorkspaceId(String workspaceId) {
        Objects.requireNonNull(workspaceId, "workspaceId");
        return sessionRepository.findByWorkspaceId(workspaceId).stream()
            .map(SessionSummaryResponse::of)
            .collect(Collectors.toList());
    }

    public Optional<ParserInfo> findReportParserInfo(String sessionId) throws IOException {
        Objects.requireNonNull(sessionId, "sessionId");

        Optional<Path> reportFile = workspaceFileStore.find(sessionId, FileSlot.REPORT);
        if (reportFile.isEmpty()) {
            return Optional.empty();
        }

        try (InputStream in = new BufferedInputStream(Files.newInputStream(reportFile.get()))) {
            return Optional.ofNullable(reportSerializer.read(in).parserInfo());
        } catch (IOException exception) {
            log.error("Failed to load report: sessionId={}", sessionId, exception);
            throw exception;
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
        if (!session.isPending()) {
            return new UploadResult.NotPending(session.getState());
        }

        return stageAndParse(session, logContent, filename, workspaceId);
    }

    private UploadResult stageAndParse(Session session, InputStream logContent, String filename, String workspaceId) {
        String sessionId = session.getId();
        String sessionName = session.getName() != null ? session.getName() : filename;
        Path tempLog = null;

        try {
            tempLog = Files.createTempFile("jit-observ-", ".log");
            Files.copy(logContent, tempLog, StandardCopyOption.REPLACE_EXISTING);
            SessionAnalysisResult parsed = SessionAnalysis.parse(sessionId, sessionName, tempLog);

            return persistReport(session, parsed, workspaceId);
        } catch (IOException ioException) {
            log.error("Failed to stage or read upload [STORAGE_ERROR]: sessionId={}", sessionId, ioException);
            sessionRepository.update(session.failed());
            return new UploadResult.Failed(sessionId, "Upload read failed");
        } catch (SessionParseException sessionParseException) {
            log.warn("Failed to parse session [INVALID_LOG]: sessionId={}", sessionId, sessionParseException);
            sessionRepository.update(session.failed());
            return new UploadResult.Failed(sessionId, sanitizedParseReason(sessionParseException.getMessage(), tempLog, filename));
        } finally {
            deleteSilently(tempLog);
        }
    }

    private UploadResult persistReport(Session session, SessionAnalysisResult parsed, String workspaceId) {
        String sessionId = session.getId();

        Path reportFile;
        long reportSize;

        try {
            reportFile = workspaceFileStore.save(sessionId, FileSlot.REPORT, reportSerializer, parsed.report());
            reportSize = Files.size(reportFile);
        } catch (IOException ioException) {
            log.error("Failed to serialise report [STORAGE_ERROR]: sessionId={}", sessionId, ioException);
            workspaceFileStore.deleteSession(sessionId);
            sessionRepository.update(session.failed());
            return new UploadResult.Failed(sessionId, "Report serialisation failed");
        }

        Session toPersist = parsed.session().toBuilder()
            .workspaceId(workspaceId)
            .createdAt(session.getCreatedAt())
            .reportPath(workspaceFileStore.relativePath(sessionId, FileSlot.REPORT))
            .reportSize(reportSize)
            .build();

        if (sessionRepository.update(toPersist).isEmpty()) {
            workspaceFileStore.deleteSession(sessionId);
            return new UploadResult.Failed(sessionId, "Session row vanished during parse");
        }

        log.info("Session processed: sessionId={}, status={}, reportSize={}", sessionId, toPersist.getStatus(), reportSize);
        return new UploadResult.Accepted(SessionResponse.of(toPersist, parsed.warning(), null));
    }

    private static void deleteSilently(Path path) {
        if (path == null) return;

        try {
            Files.deleteIfExists(path);
        } catch (IOException exception) {
            log.error("Failed to delete session [STORAGE_ERROR]: path={}", path, exception);
        }
    }

    private static String sanitizedParseReason(String detail, Path tempLog, String filename) {
        if (detail == null || detail.isBlank()) return "Log could not be parsed";

        if (tempLog != null) {
            String displayName = filename == null || filename.isBlank() ? "uploaded log" : filename;
            detail = detail.replace(tempLog.toString(), displayName);

        }
        return detail;
    }
}
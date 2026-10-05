package com.observe.session;

import com.observe.controller.dto.SessionSummary;
import com.observe.workspace.FileSlot;
import com.observe.workspace.WorkspaceRepository;
import com.observe.workspace.WorkspaceStore;
import lombok.extern.slf4j.Slf4j;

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

    public Optional<Session> findById(String id) {
        Objects.requireNonNull(id, "id");
        return sessionRepository.findById(id);
    }

    public boolean deleteById(String id) {
        Objects.requireNonNull(id, "id");
        return sessionRepository.delete(id);
    }

    public List<SessionSummary> findAllByWorkspaceId(String workspaceId) {
        return sessionRepository.findByWorkspaceId(workspaceId).stream()
            .map(SessionSummary::of)
            .collect(Collectors.toList());
    }

    public UploadResult upload(String workspaceId, String sessionId, InputStream logContent, String filename) {
        Objects.requireNonNull(workspaceId, "workspaceId");
        Objects.requireNonNull(sessionId, "sessionId");
        Objects.requireNonNull(logContent, "logContent");

        if (workspaceRepository.findById(workspaceId).isEmpty()) {
            return new UploadResult.WorkspaceMissing(workspaceId);
        }

        Session session = sessionRepository.findById(sessionId).orElse(null);
        if (session == null) {
            return new UploadResult.SessionMissing(sessionId);
        }
        if (session.getState() != Session.State.PENDING) {
            return new UploadResult.NotPending(session.getState());
        }

        // jitwatch parser needs a File, so stage the upload in a system temp
        // file, parse it, and drop the temp file in `finally`.
        Path tempLog = null;
        SessionReport parsed;
        try {
            tempLog = Files.createTempFile("jit-observ-", ".log");
            Files.copy(logContent, tempLog, StandardCopyOption.REPLACE_EXISTING);
            parsed = SessionFactory.parse(sessionId, filename, tempLog);
        } catch (IOException e) {
            log.error("Failed to stage or read upload: sessionId={}", sessionId, e);
            sessionRepository.update(session.failed("Upload read failed: " + e.getMessage()));
            return new UploadResult.Failed(sessionId, "Upload read failed");
        } catch (SessionParseException e) {
            log.error("Failed to parse session: sessionId={}", sessionId, e);
            sessionRepository.update(session.failed(e.getMessage()));
            return new UploadResult.Failed(sessionId, e.getMessage());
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
            reportFile = workspaceStore.save(sessionId, FileSlot.REPORT, reportSerializer, parsed.getReport());
            reportSize = Files.size(reportFile);
        } catch (IOException e) {
            log.error("Failed to serialise report: sessionId={}", sessionId, e);
            workspaceStore.deleteSession(sessionId);
            sessionRepository.update(session.failed("Report serialisation failed: " + e.getMessage()));
            return new UploadResult.Failed(sessionId, "Report serialisation failed");
        }

        // Persist DONE state plus the report path and size. The runner stays on disk.
        String relativePath = workspaceStore.relativePath(sessionId, FileSlot.REPORT);
        Session toPersist = parsed.toSession().withReport(relativePath, reportSize);

        if (sessionRepository.update(toPersist).isEmpty()) {
            workspaceStore.deleteSession(sessionId);
            return new UploadResult.Failed(sessionId, "Session row vanished during parse");
        }

        SessionReport response = parsed.toBuilder()
            .reportPath(relativePath)
            .reportSize(reportSize)
            .build();

        log.info("Session processed: sessionId={}, status={}, reportSize={}",
            sessionId, response.getStatus(), reportSize);
        return new UploadResult.Accepted(response);
    }
}
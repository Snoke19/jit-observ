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

    public static Path uploadDirectory() {
        return Path.of(System.getProperty("java.io.tmpdir"), "jit-observ-uploads");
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

    public Optional<ParserInfo> findReportParserInfo(Session session) throws IOException {
        Objects.requireNonNull(session, "session");
        if (!session.isDone()) return Optional.empty();
        String sessionId = session.getId();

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

    /**
     * Uploads and parses a log for a session.
     *
     * <p>The caller owns {@code logContent} and must close it; this method never
     * closes the stream. The HTTP layer already enforces the multipart size
     * limit (see {@code ApiServer#configureHttp}), so the stream is copied to a
     * temporary file without a second, in-memory size check.
     *
     * <p>The session is claimed with a single conditional database update before
     * parsing starts. If another request already claimed it, no parsing happens
     * and {@link UploadResult.NotPending} reports the current state.
     */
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

        // Fast path: do not queue behind an in-flight parse just to learn the row is not claimable.
        if (session.getState() != Session.State.PENDING && session.getState() != Session.State.FAILED) {
            return new UploadResult.NotPending(session.getState());
        }

        if (!sessionRepository.claimForProcessing(sessionId, workspaceId)) {
            return sessionRepository.findByIdAndWorkspaceId(sessionId, workspaceId)
                .<UploadResult>map(current -> new UploadResult.NotPending(current.getState()))
                .orElseGet(() -> new UploadResult.SessionMissing(sessionId));
        }

        return stageAndParse(session, logContent, filename, workspaceId);
    }

    private UploadResult stageAndParse(Session session, InputStream logContent, String filename, String workspaceId) {
        String sessionId = session.getId();
        String sessionName = session.getName() != null ? session.getName() : filename;
        Path tempLog = null;

        try {
            // Kept separate from persistent reports; crash leftovers require operator cleanup.
            Path uploadDirectory = uploadDirectory();
            Files.createDirectories(uploadDirectory);
            tempLog = Files.createTempFile(uploadDirectory, "upload-", ".log");
            Files.copy(logContent, tempLog, StandardCopyOption.REPLACE_EXISTING);
            SessionAnalysisResult parsed = SessionAnalysis.parse(sessionId, sessionName, tempLog);

            return persistReport(session, parsed, workspaceId);
        } catch (IOException ioException) {
            log.error("Failed to stage or read upload [STORAGE_ERROR]: sessionId={}", sessionId, ioException);
            sessionRepository.update(session.failed());
            return new UploadResult.StorageFailed(sessionId);
        } catch (SessionParseException sessionParseException) {
            if (causedByIOException(sessionParseException)) {
                log.error("Failed to read staged log [STORAGE_ERROR]: sessionId={}", sessionId, sessionParseException);
                sessionRepository.update(session.failed());
                return new UploadResult.StorageFailed(sessionId);
            }
            log.warn("Failed to parse session [INVALID_LOG]: sessionId={}", sessionId, sessionParseException);
            sessionRepository.update(session.failed());
            return new UploadResult.InvalidLog(sessionId, sanitizedParseReason(sessionParseException.getMessage(), tempLog, filename));
        } catch (RuntimeException runtimeException) {
            log.error("Unexpected failure during upload [STORAGE_ERROR]: sessionId={}", sessionId, runtimeException);
            deleteSessionFiles(sessionId);
            sessionRepository.update(session.failed());
            throw runtimeException;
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
            deleteSessionFiles(sessionId);
            sessionRepository.update(session.failed());
            return new UploadResult.StorageFailed(sessionId);
        }

        Session toPersist = parsed.session().toBuilder()
            .workspaceId(workspaceId)
            .createdAt(session.getCreatedAt())
            .reportPath(workspaceFileStore.relativePath(sessionId, FileSlot.REPORT))
            .reportSize(reportSize)
            .build();

        if (sessionRepository.update(toPersist).isEmpty()) {
            deleteSessionFiles(sessionId);
            return new UploadResult.SessionMissing(sessionId);
        }

        log.info("Session processed: sessionId={}, status={}, reportSize={}", sessionId, toPersist.getStatus(), reportSize);
        return new UploadResult.Accepted(SessionResponse.of(toPersist, parsed.warning(), null));
    }

    private void deleteSessionFiles(String sessionId) {
        try {
            workspaceFileStore.deleteSession(sessionId);
        } catch (RuntimeException exception) {
            log.warn("Failed to clean up session files: sessionId={}", sessionId, exception);
        }
    }

    private static void deleteSilently(Path path) {
        if (path == null) return;

        try {
            Files.deleteIfExists(path);
        } catch (IOException exception) {
            log.error("Failed to delete session [STORAGE_ERROR]: path={}", path, exception);
        }
    }

    private static boolean causedByIOException(Throwable failure) {
        for (Throwable cause = failure; cause != null; cause = cause.getCause()) {
            if (cause instanceof IOException) return true;
        }
        return false;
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
package com.observe.session;

import com.observe.analysis.SessionAnalysis;
import com.observe.analysis.SessionAnalysisResult;
import com.observe.analysis.model.ParserInfo;
import com.observe.exception.*;
import com.observe.session.dto.SessionResponse;
import com.observe.session.dto.SessionSummaryResponse;
import com.observe.session.file_store.FileSlot;
import com.observe.session.file_store.SessionFileStore;
import com.observe.session.model.Session;
import com.observe.session.repository.SessionRepository;
import com.observe.session.serialization.ReportSerializer;
import com.observe.shared.persistence.jdbc.JdbcException;
import com.observe.workspace.repository.WorkspaceRepository;
import lombok.extern.slf4j.Slf4j;
import org.sqlite.SQLiteErrorCode;
import org.sqlite.SQLiteException;

import java.io.BufferedInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;

@Slf4j
public class SessionService {

    private final ReportSerializer reportSerializer;
    private final SessionFileStore sessionFileStore;
    private final SessionRepository sessionRepository;
    private final WorkspaceRepository workspaceRepository;

    public SessionService(ReportSerializer reportSerializer,
                          SessionRepository sessionRepository,
                          SessionFileStore sessionFileStore,
                          WorkspaceRepository workspaceRepository) {
        this.reportSerializer = Objects.requireNonNull(reportSerializer, "reportSerializer");
        this.sessionFileStore = Objects.requireNonNull(sessionFileStore, "sessionFileStore");
        this.sessionRepository = Objects.requireNonNull(sessionRepository, "sessionRepository");
        this.workspaceRepository = Objects.requireNonNull(workspaceRepository, "workspaceRepository");
    }

    public static Path temporaryUploadDirectory() {
        return Path.of(System.getProperty("java.io.tmpdir"), "jit-observ-uploads");
    }

    public Optional<Session> create(String workspaceId) {
        Objects.requireNonNull(workspaceId, "workspaceId");

        Session session = Session.builder()
            .id(UUID.randomUUID())
            .workspaceId(workspaceId)
            .state(Session.State.PENDING)
            .createdAt(Instant.now())
            .build();

        try {
            return sessionRepository.save(session, workspaceId);
        } catch (JdbcException exception) {
            // The foreign key is the only authority on whether the workspace still exists.
            if (isForeignKeyViolation(exception)) {
                log.debug("Cannot create session — workspace not found: workspaceId={}", workspaceId);
                return Optional.empty();
            }

            throw exception;
        }
    }

    public Optional<Session> find(String sessionId, String workspaceId) {
        Objects.requireNonNull(sessionId, "sessionId");
        Objects.requireNonNull(workspaceId, "workspaceId");
        return sessionRepository.findByIdAndWorkspaceId(sessionId, workspaceId);
    }

    public boolean delete(String sessionId, String workspaceId) {
        Objects.requireNonNull(sessionId, "sessionId");
        Objects.requireNonNull(workspaceId, "workspaceId");

        if (!sessionRepository.deleteByIdAndWorkspaceId(sessionId, workspaceId)) return false;

        try {
            sessionFileStore.delete(sessionId);
        } catch (RuntimeException exception) {
            log.error("Session record deleted but filesystem cleanup failed: sessionId={}", sessionId, exception);
        }

        return true;
    }

    public List<SessionSummaryResponse> findSummariesByWorkspaceId(String workspaceId) {
        Objects.requireNonNull(workspaceId, "workspaceId");

        return sessionRepository.findByWorkspaceId(workspaceId).stream()
            .map(SessionSummaryResponse::of)
            .collect(Collectors.toList());
    }

    public Optional<ParserInfo> findReportParserInfo(Session session) throws IOException {
        Objects.requireNonNull(session, "session");
        if (!session.isDone()) return Optional.empty();

        String sessionId = session.getId().toString();
        Optional<Path> reportFile = sessionFileStore.find(sessionId, FileSlot.REPORT);
        if (reportFile.isEmpty()) {
            return Optional.empty();
        }

        try (InputStream reportInputStream = new BufferedInputStream(Files.newInputStream(reportFile.get()))) {
            return Optional.ofNullable(reportSerializer.read(reportInputStream).parserInfo());
        } catch (IOException exception) {
            log.error("Failed to load report: sessionId={}", sessionId, exception);

            throw exception;
        }
    }

    public SessionResponse uploadLog(String workspaceId, String sessionId, InputStream logInputStream, String originalFilename) {
        Objects.requireNonNull(workspaceId, "workspaceId");
        Objects.requireNonNull(sessionId, "sessionId");
        Objects.requireNonNull(logInputStream, "logInputStream");

        if (!workspaceRepository.exists(workspaceId)) {
            throw new WorkspaceMissingException(workspaceId);
        }

        Session session = sessionRepository.findByIdAndWorkspaceId(sessionId, workspaceId)
            .orElseThrow(() -> new SessionMissingException(sessionId));

        if (session.getState() != Session.State.PENDING && session.getState() != Session.State.FAILED) {
            throw new NotPendingException(session.getState());
        }

        if (!sessionRepository.claimForProcessing(sessionId, workspaceId)) {
            Session currentSession = sessionRepository.findByIdAndWorkspaceId(sessionId, workspaceId)
                .orElseThrow(() -> new SessionMissingException(sessionId));

            throw new NotPendingException(currentSession.getState());
        }

        return processUpload(session, logInputStream, originalFilename, workspaceId);
    }

    private SessionResponse processUpload(Session session, InputStream logInputStream, String originalFilename, String workspaceId) {
        String sessionId = session.getId().toString();
        String analysisSessionName = session.getName() != null ? session.getName() : originalFilename;
        Path stagedLogFile = null;

        try {
            Path temporaryUploadDirectory = temporaryUploadDirectory();
            Files.createDirectories(temporaryUploadDirectory);
            stagedLogFile = Files.createTempFile(temporaryUploadDirectory, "upload-", ".log");
            Files.copy(logInputStream, stagedLogFile, StandardCopyOption.REPLACE_EXISTING);
            SessionAnalysisResult analysisResult = SessionAnalysis.parse(sessionId, analysisSessionName, stagedLogFile);

            return saveReportAndUpdateSession(session, analysisResult, workspaceId);
        } catch (IOException ioException) {
            log.error("Failed to stage or read upload [STORAGE_ERROR]: sessionId={}", sessionId, ioException);

            sessionRepository.update(session.failed());

            throw new StorageFailedException(sessionId, ioException);
        } catch (SessionParseException parseException) {
            if (hasIOExceptionCause(parseException)) {
                log.error("Failed to read staged log [STORAGE_ERROR]: sessionId={}", sessionId, parseException);
                sessionRepository.update(session.failed());
                throw new StorageFailedException(sessionId, parseException);
            }
            log.error("Failed to parse session [INVALID_LOG]: sessionId={}", sessionId, parseException);

            sessionRepository.update(session.failed());

            throw new InvalidLogFileException(sessionId, sanitizeParseErrorMessage(parseException.getMessage(), stagedLogFile, originalFilename));
        } catch (StorageFailedException | SessionMissingException uploadException) {
            throw uploadException;
        } catch (Exception exception) {
            log.error("Unexpected unpredicted exception during upload: sessionId={}, type={}, message={}",
                sessionId, exception.getClass().getName(), exception.getMessage(), exception);

            deleteSessionFiles(sessionId);
            sessionRepository.update(session.failed());

            throw (RuntimeException) exception;
        } finally {
            deleteTemporaryFile(stagedLogFile);
        }
    }

    private SessionResponse saveReportAndUpdateSession(Session session, SessionAnalysisResult analysisResult, String workspaceId) {
        String sessionId = session.getId().toString();

        Path reportFile;
        long reportFileSize;

        try {
            reportFile = sessionFileStore.write(
                sessionId,
                FileSlot.REPORT,
                out -> reportSerializer.write(analysisResult.report(), out)
            );
            reportFileSize = Files.size(reportFile);
        } catch (IOException ioException) {
            log.error("Failed to serialise report [STORAGE_ERROR]: sessionId={}", sessionId, ioException);

            deleteSessionFiles(sessionId);
            sessionRepository.update(session.failed());

            throw new StorageFailedException(sessionId, ioException);
        }

        Session analyzed = analysisResult.session();
        Session updatedSession = Session.builder()
            .id(UUID.fromString(analyzed.getId().toString()))
            .name(analyzed.getName())
            .state(analyzed.getState())
            .status(analyzed.getStatus())
            .workspaceId(workspaceId)
            .createdAt(session.getCreatedAt())
            .reportPath(sessionFileStore.relativePath(sessionId, FileSlot.REPORT))
            .reportFileSize(reportFileSize)
            .build();

        if (sessionRepository.update(updatedSession).isEmpty()) {
            deleteSessionFiles(sessionId);
            throw new SessionMissingException(sessionId);
        }

        return new SessionResponse(updatedSession);
    }

    private void deleteSessionFiles(String sessionId) {
        try {
            sessionFileStore.delete(sessionId);
        } catch (RuntimeException exception) {
            log.error("Failed to clean up session files: sessionId={}", sessionId, exception);
        }
    }

    private static void deleteTemporaryFile(Path temporaryFile) {
        if (temporaryFile == null) return;

        try {
            Files.deleteIfExists(temporaryFile);
        } catch (IOException exception) {
            log.error("Failed to delete session [STORAGE_ERROR]: temporaryFile={}", temporaryFile, exception);
        }
    }

    private static boolean hasIOExceptionCause(Throwable failure) {
        for (Throwable cause = failure; cause != null; cause = cause.getCause()) {
            if (cause instanceof IOException) return true;
        }
        return false;
    }

    private static boolean isForeignKeyViolation(Throwable failure) {
        for (Throwable cause = failure; cause != null; cause = cause.getCause()) {
            if (cause instanceof SQLiteException sqlite
                && sqlite.getResultCode() == SQLiteErrorCode.SQLITE_CONSTRAINT_FOREIGNKEY) {
                return true;
            }
        }
        return false;
    }

    private static String sanitizeParseErrorMessage(String parseErrorMessage, Path stagedLogFile, String originalFilename) {
        if (parseErrorMessage == null || parseErrorMessage.isBlank()) return "Log could not be analyzed";

        if (stagedLogFile != null) {
            String displayFilename = originalFilename == null || originalFilename.isBlank() ? "uploaded log" : originalFilename;
            parseErrorMessage = parseErrorMessage.replace(stagedLogFile.toString(), displayFilename);

        }
        return parseErrorMessage;
    }
}
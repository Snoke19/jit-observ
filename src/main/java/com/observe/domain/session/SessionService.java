package com.observe.domain.session;

import com.observe.domain.analysis.AnalysisReport;
import com.observe.domain.analysis.report.deoptimization.DeoptimizationInfo;
import com.observe.domain.analysis.report.parserinfo.ParserInfo;
import com.observe.domain.analysis.report.timeline.CompilationTimelineEvent;
import com.observe.domain.compiled_methods.model.CompiledMethodInfo;
import com.observe.domain.compiled_methods.model.CompiledMethodsInfo;
import com.observe.domain.compiled_methods.repository.CompiledMethodRepository;
import com.observe.domain.jitlog.JitLogAnalysis;
import com.observe.domain.jitlog.JitLogAnalysisResult;
import com.observe.domain.jitlog.parser.ParseConfiguration;
import com.observe.domain.session.dto.SessionListResponse;
import com.observe.domain.session.dto.SessionParseInfo;
import com.observe.domain.session.dto.SessionResponse;
import com.observe.domain.session.dto.SessionSummaryResponse;
import com.observe.domain.session.model.Session;
import com.observe.domain.session.report.SessionReportStore;
import com.observe.domain.session.repository.SessionRepository;
import com.observe.domain.workspace.model.Workspace;
import com.observe.domain.workspace.repository.WorkspaceRepository;
import com.observe.exception.*;
import com.observe.shared.persistence.PersistenceConstraintViolationException;
import com.observe.shared.transaction.TransactionManager;
import lombok.extern.slf4j.Slf4j;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Instant;
import java.util.*;

@Slf4j
public class SessionService {

    private final SessionReportStore sessionReportStore;
    private final SessionRepository sessionRepository;
    private final WorkspaceRepository workspaceRepository;
    private final CompiledMethodRepository compiledMethodRepository;
    private final TransactionManager transactionManager;

    public SessionService(SessionReportStore sessionReportStore,
                          SessionRepository sessionRepository,
                          WorkspaceRepository workspaceRepository,
                          CompiledMethodRepository compiledMethodRepository,
                          TransactionManager transactionManager) {
        this.sessionReportStore = Objects.requireNonNull(sessionReportStore, "sessionReportStore");
        this.sessionRepository = Objects.requireNonNull(sessionRepository, "sessionRepository");
        this.workspaceRepository = Objects.requireNonNull(workspaceRepository, "workspaceRepository");
        this.compiledMethodRepository = Objects.requireNonNull(compiledMethodRepository, "compiledMethodRepository");
        this.transactionManager = Objects.requireNonNull(transactionManager, "transactionManager");
    }

    public static Path temporaryUploadDirectory() {
        return Path.of(System.getProperty("java.io.tmpdir"), "jit-observ-uploads");
    }

    public SessionResponse createAndUpload(String workspaceId, String name, InputStream logStream, String fileName, ParseConfiguration configuration) {
        Objects.requireNonNull(workspaceId, "workspaceId");
        Objects.requireNonNull(name, "name");
        Objects.requireNonNull(logStream, "logStream");
        Objects.requireNonNull(configuration, "configuration");
        workspaceId = workspaceId.toLowerCase(Locale.ROOT);

        Session session = Session.builder()
            .id(UUID.randomUUID())
            .name(name)
            .workspaceId(workspaceId)
            .state(Session.State.RUNNING)
            .createdAt(Instant.now())
            .build();

        try {
            sessionRepository.save(session, workspaceId);
        } catch (PersistenceConstraintViolationException exception) {
            if (exception.getType() == PersistenceConstraintViolationException.Type.FOREIGN_KEY) {
                log.debug("Cannot create session — workspace not found: workspaceId={}", workspaceId);
                throw new WorkspaceMissingException(workspaceId);
            }
            throw exception;
        }

        return processUpload(session, logStream, fileName, configuration);
    }

    public Optional<Session> findByIdAndWorkspaceId(String sessionId, String workspaceId) {
        Objects.requireNonNull(sessionId, "sessionId");
        Objects.requireNonNull(workspaceId, "workspaceId");
        String id = sessionId.toLowerCase(Locale.ROOT);
        String workspace = workspaceId.toLowerCase(Locale.ROOT);
        return sessionRepository.findByIdAndWorkspaceId(id, workspace);
    }

    public void delete(String sessionId, String workspaceId) {
        Objects.requireNonNull(sessionId, "sessionId");
        Objects.requireNonNull(workspaceId, "workspaceId");
        String id = sessionId.toLowerCase(Locale.ROOT);
        String workspace = workspaceId.toLowerCase(Locale.ROOT);

        if (!sessionRepository.deleteByIdAndWorkspaceId(id, workspace)) {
            throw new SessionNotFoundException(id);
        }

        try {
            sessionReportStore.delete(id);
        } catch (RuntimeException exception) {
            log.error("Session record deleted but filesystem cleanup failed: sessionId={}", id, exception);
        }
    }

    public SessionListResponse findSummariesByWorkspaceId(String workspaceId) {
        Objects.requireNonNull(workspaceId, "workspaceId");
        String id = workspaceId.toLowerCase(Locale.ROOT);

        List<SessionSummaryResponse> sessionSummaries = sessionRepository.findByWorkspaceId(id).stream()
            .map(SessionSummaryResponse::new)
            .toList();

        String workspaceName = workspaceRepository.findById(id)
            .map(Workspace::name)
            .orElse(null);

        return new SessionListResponse(sessionSummaries, workspaceName);
    }

    public SessionParseInfo findReportParserInfo(String workspaceId, String sessionId) {
        Session session = findByIdAndWorkspaceId(sessionId, workspaceId)
            .orElseThrow(() -> new SessionNotFoundException(sessionId));

        ParserInfo parserInfo = findAnalysisReport(session, sessionId).getParserInfo();
        if (parserInfo == null) {
            throw new ReportFileNotFoundException(sessionId);
        }
        return new SessionParseInfo(session.getId().toString(), session.getState(), session.getStatus(), session.getName(), parserInfo);
    }

    public List<CompilationTimelineEvent> findCompilationTimeline(String workspaceId, String sessionId) {
        Session session = findByIdAndWorkspaceId(sessionId, workspaceId)
            .orElseThrow(() -> new SessionNotFoundException(sessionId));

        List<CompilationTimelineEvent> timeline = findAnalysisReport(session, sessionId).getCompilationTimeline();
        return timeline == null ? List.of() : timeline;
    }

    public List<DeoptimizationInfo> findDeoptimizationTimeline(String workspaceId, String sessionId) {
        Session session = findByIdAndWorkspaceId(sessionId, workspaceId)
            .orElseThrow(() -> new SessionNotFoundException(sessionId));

        List<DeoptimizationInfo> timeline = findAnalysisReport(session, sessionId).getDeoptimizationTimeline();
        return timeline == null ? List.of() : timeline;
    }

    /**
     * Identity fields of every compiled method, in the report's order, for
     * clients that only need to list and identify methods.
     */
    public AnalysisReport findAnalysisReport(Session session, String sessionId) {
        String id = session.getId().toString();
        if (!session.isDone()) {
            throw new ReportFileNotFoundException(id);
        }

        try {
            return sessionReportStore.read(id)
                .orElseThrow(() -> new ReportFileNotFoundException(sessionId));
        } catch (IOException exception) {
            log.error("Failed to load report: sessionId={}", id, exception);
            throw new SerializeReadException("Report could not be read", exception);
        }
    }

    private SessionResponse processUpload(Session session, InputStream logStream, String originalFilename, ParseConfiguration configuration) {
        String sessionId = session.getId().toString();
        String sessionName = session.getName();
        Path stagedLogFile = null;

        try {
            Path temporaryUploadDirectory = temporaryUploadDirectory();
            Files.createDirectories(temporaryUploadDirectory);
            stagedLogFile = Files.createTempFile(temporaryUploadDirectory, "upload-", ".log");
            Files.copy(logStream, stagedLogFile, StandardCopyOption.REPLACE_EXISTING);
            JitLogAnalysisResult analysisResult = JitLogAnalysis.parse(sessionId, originalFilename, stagedLogFile, configuration);

            return saveReportAndUpdateSession(session, sessionName, analysisResult);
        } catch (IOException ioException) {
            log.error("Failed to stage or read upload [STORAGE_ERROR]: sessionId={}", sessionId, ioException);

            StorageFailedException failure = new StorageFailedException(sessionId, ioException);
            markFailed(session, failure);
            throw failure;
        } catch (SessionParseException parseException) {
            if (hasIOExceptionCause(parseException)) {
                log.error("Failed to read staged log [STORAGE_ERROR]: sessionId={}", sessionId, parseException);
                StorageFailedException failure = new StorageFailedException(sessionId, parseException);
                markFailed(session, failure);
                throw failure;
            }
            log.error("Failed to parse session [INVALID_LOG]: sessionId={}", sessionId, parseException);

            InvalidLogFileException failure = new InvalidLogFileException(sessionId, sanitizeParseErrorMessage(parseException.getMessage(), stagedLogFile, originalFilename));
            markFailed(session, failure);
            throw failure;
        } catch (StorageFailedException | SessionNotFoundException uploadException) {
            throw uploadException;
        } catch (RuntimeException exception) {
            log.error("Unexpected unpredicted exception during upload: sessionId={}, type={}, message={}",
                sessionId, exception.getClass().getName(), exception.getMessage(), exception);

            deleteSessionFiles(sessionId);
            markFailed(session, exception);

            throw exception;
        } finally {
            deleteTemporaryFile(stagedLogFile);
        }
    }

    private SessionResponse saveReportAndUpdateSession(Session session, String name, JitLogAnalysisResult analysisResult) {
        String sessionId = session.getId().toString();
        long reportFileSize = writeReportFile(session, analysisResult.report());
        Session updatedSession = session.copy(
            name,
            Session.State.DONE,
            analysisResult.status(),
            reportFileSize
        );

        try {
            Session updated = transactionManager.execute(() -> {
                persistCompiledMethods(sessionId, analysisResult.report());
                return sessionRepository.update(updatedSession)
                    .orElseThrow(() -> new SessionNotFoundException(sessionId));
            });
            return new SessionResponse(updated);
        } catch (RuntimeException exception) {
            deleteSessionFiles(sessionId);
            throw exception;
        }
    }

    private long writeReportFile(Session session, AnalysisReport report) {
        String sessionId = session.getId().toString();
        try {
            return sessionReportStore.write(sessionId, report);
        } catch (IOException ioException) {
            log.error("Failed to serialise report [STORAGE_ERROR]: sessionId={}", sessionId, ioException);

            deleteSessionFiles(sessionId);
            StorageFailedException failure = new StorageFailedException(sessionId, ioException);
            markFailed(session, failure);
            throw failure;
        }
    }

    private void persistCompiledMethods(String sessionId, AnalysisReport report) {
        CompiledMethodsInfo compiledMethods = report.getCompiledMethodsInfo();
        if (compiledMethods == null || compiledMethods.getMethods().isEmpty()) {
            return;
        }

        List<CompiledMethodInfo> methods = compiledMethods.getMethods();
        UUID id = UUID.fromString(sessionId);
        methods.forEach(method -> method.setSessionId(id));

        compiledMethodRepository.saveAll(id, methods);
    }

    /**
     * Best-effort failure marking during upload failure handling: the primary
     * failure keeps propagating, so neither a persistence failure while marking
     * the session FAILED nor a session that no longer exists may replace it.
     * The secondary persistence failure is logged and attached as suppressed
     * to the primary failure; the disappearance is only logged.
     */
    private void markFailed(Session session, Throwable primaryFailure) {
        try {
            if (sessionRepository.update(session.failed()).isEmpty()) {
                log.warn("Session disappeared before it could be marked FAILED: sessionId={}", session.getId());
            }
        } catch (RuntimeException failure) {
            log.error("Failed to mark session FAILED: sessionId={}", session.getId(), failure);
            primaryFailure.addSuppressed(failure);
        }
    }

    private void deleteSessionFiles(String sessionId) {
        try {
            sessionReportStore.delete(sessionId);
        } catch (RuntimeException exception) {
            log.error("Failed to clean up session files: sessionId={}", sessionId, exception);
        }
    }

    private void deleteTemporaryFile(Path temporaryFile) {
        if (temporaryFile == null) return;

        try {
            Files.deleteIfExists(temporaryFile);
        } catch (IOException exception) {
            log.error("Failed to delete session [STORAGE_ERROR]: temporaryFile={}", temporaryFile, exception);
        }
    }

    private boolean hasIOExceptionCause(Throwable failure) {
        for (Throwable cause = failure; cause != null; cause = cause.getCause()) {
            if (cause instanceof IOException) return true;
        }
        return false;
    }

    private String sanitizeParseErrorMessage(String parseErrorMessage, Path stagedLogFile, String originalFilename) {
        if (parseErrorMessage == null || parseErrorMessage.isBlank()) return "Log could not be analyzed";

        if (stagedLogFile != null) {
            String displayFilename = originalFilename == null || originalFilename.isBlank() ? "uploaded log" : originalFilename;
            parseErrorMessage = parseErrorMessage.replace(stagedLogFile.toString(), displayFilename);

        }
        return parseErrorMessage;
    }
}

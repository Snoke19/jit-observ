package com.observe.domain.session;

import com.observe.domain.analysis.SessionAnalysis;
import com.observe.domain.analysis.SessionAnalysisResult;
import com.observe.domain.analysis.model.AnalysisReport;
import com.observe.domain.analysis.model.CompilationTimelineEvent;
import com.observe.domain.analysis.model.ParserInfo;
import com.observe.domain.analysis.model.methods.CompiledMethodInfo;
import com.observe.domain.analysis.model.methods.CompiledMethodsInfo;
import com.observe.domain.analysis.parser.configuration.ParseConfiguration;
import com.observe.domain.session.dto.SessionListResponse;
import com.observe.domain.session.dto.SessionParseInfo;
import com.observe.domain.session.dto.SessionResponse;
import com.observe.domain.session.dto.SessionSummaryResponse;
import com.observe.domain.session.dto.methods.MethodInfoDto;
import com.observe.domain.session.dto.methods.MethodOptionDto;
import com.observe.domain.session.dto.methods.MethodsGeneralDto;
import com.observe.domain.session.file_store.FileSlot;
import com.observe.domain.session.file_store.SessionFileStore;
import com.observe.domain.session.mapper.MethodInfoMapper;
import com.observe.domain.session.mapper.MethodsGeneralMapper;
import com.observe.domain.session.model.Session;
import com.observe.domain.session.repository.SessionRepository;
import com.observe.domain.session.serialization.ReportSerializer;
import com.observe.domain.workspace.model.Workspace;
import com.observe.domain.workspace.repository.WorkspaceRepository;
import com.observe.exception.*;
import com.observe.shared.persistence.PersistenceConstraintViolationException;
import lombok.extern.slf4j.Slf4j;

import java.io.BufferedInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Instant;
import java.util.*;
import java.util.stream.Stream;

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

    public Optional<Session> find(String sessionId, String workspaceId) {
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
            sessionFileStore.delete(id);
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
        Session session = find(sessionId, workspaceId)
            .orElseThrow(() -> new SessionNotFoundException(sessionId));

        ParserInfo parserInfo = findAnalysisReport(session, sessionId).getParserInfo();
        if (parserInfo == null) {
            throw new ReportFileNotFoundException(sessionId);
        }
        return new SessionParseInfo(session.getId().toString(), session.getState(), session.getStatus(), session.getName(), parserInfo);
    }

    public MethodInfoDto getMethodById(String workspaceId, String sessionId, UUID methodId) {
        Session session = find(sessionId, workspaceId).orElseThrow(() -> new SessionNotFoundException(sessionId));

        CompiledMethodsInfo compiledMethodsInfo = findAnalysisReport(session, sessionId).getCompiledMethodsInfo();
        if (compiledMethodsInfo == null) throw new ReportFileNotFoundException(sessionId);

        CompiledMethodInfo info = compiledMethodsInfo.getMethods().stream()
            .filter(data -> methodId.equals(data.getMethodId()))
            .findFirst()
            .orElseThrow(() -> new MethodNotFoundException(methodId.toString()));

        return MethodInfoMapper.INSTANCE.toDto(info);
    }

    public List<CompilationTimelineEvent> findCompilationTimeline(String workspaceId, String sessionId) {
        Session session = find(sessionId, workspaceId)
            .orElseThrow(() -> new SessionNotFoundException(sessionId));

        List<CompilationTimelineEvent> timeline = findAnalysisReport(session, sessionId).getCompilationTimeline();
        return timeline == null ? List.of() : timeline;
    }

    public MethodsGeneralDto findReportMethods(String workspaceId, String sessionId, String packageFilter, String search) {
        Session session = find(sessionId, workspaceId).orElseThrow(() -> new SessionNotFoundException(sessionId));

        CompiledMethodsInfo compiledMethodsInfo = findAnalysisReport(session, sessionId).getCompiledMethodsInfo();
        if (compiledMethodsInfo == null) {
            throw new ReportFileNotFoundException(sessionId);
        }

        // Tokens are comma-separated package prefixes; without any, the table is unfiltered.
        List<String> packageTokens = packageFilter == null || packageFilter.isBlank()
            ? List.of()
            : Stream.of(packageFilter.split(",")).map(String::trim).filter(token -> !token.isEmpty()).toList();

        List<CompiledMethodInfo> packageMatched = compiledMethodsInfo.getMethods().stream()
            .filter(method -> packageTokens.isEmpty()
                || MethodFilter.matchesAnyPackageFilter(method.getClassSignature(), packageTokens))
            .toList();

        List<CompiledMethodInfo> matched = packageMatched.stream()
            .filter(method -> MethodFilter.matchesSearchFilter(method, search))
            .toList();

        CompiledMethodsInfo scoped = CompiledMethodsInfo.of(matched);

        return MethodsGeneralMapper.INSTANCE.toDto(scoped);
    }

    private static String packageNameOf(String classSignature) {
        int lastDot = classSignature.lastIndexOf('.');
        return lastDot > 0 ? classSignature.substring(0, lastDot) : null;
    }

    /**
     * Counts the methods of a session per package, including every ancestor
     * package prefix ({@code com}, {@code com.demo}, {@code com.demo.service}) so
     * the UI can show a hierarchical filter.
     */
    public Map<String, Integer> findMethodPackages(String workspaceId, String sessionId) {
        Session session = find(sessionId, workspaceId).orElseThrow(() -> new SessionNotFoundException(sessionId));

        CompiledMethodsInfo compiledMethodsInfo = findAnalysisReport(session, sessionId).getCompiledMethodsInfo();
        if (compiledMethodsInfo == null) {
            throw new ReportFileNotFoundException(sessionId);
        }

        Map<String, Integer> counts = new HashMap<>();

        for (CompiledMethodInfo method : compiledMethodsInfo.getMethods()) {

            if (method.getClassSignature() == null) {
                continue;
            }

            String methodPackage = packageNameOf(method.getClassSignature());
            if (methodPackage == null) {
                continue;
            }

            int dot = methodPackage.indexOf('.');

            while (dot != -1) {
                counts.merge(methodPackage.substring(0, dot), 1, Integer::sum);
                dot = methodPackage.indexOf('.', dot + 1);
            }

            counts.merge(methodPackage, 1, Integer::sum);
        }

        return counts;
    }

    /**
     * Identity fields of every compiled method, in the report's order, for
     * clients that only need to list and identify methods.
     */
    public List<MethodOptionDto> findMethodOptions(String workspaceId, String sessionId) {
        Session session = find(sessionId, workspaceId).orElseThrow(() -> new SessionNotFoundException(sessionId));

        CompiledMethodsInfo compiledMethodsInfo = findAnalysisReport(session, sessionId).getCompiledMethodsInfo();
        if (compiledMethodsInfo == null) {
            throw new ReportFileNotFoundException(sessionId);
        }

        return compiledMethodsInfo.getMethods().stream()
            .map(method -> MethodOptionDto.builder()
                .methodId(method.getMethodId().toString())
                .methodName(method.getMemberName())
                .signature(method.getClassSignature())
                .returnTypeName(method.getReturnTypeName())
                .paramTypeNames(method.getParamTypeNames())
                .build())
            .toList();
    }

    public AnalysisReport findAnalysisReport(Session session, String sessionId) {
        String id = session.getId().toString();
        if (!session.isDone()) {
            throw new ReportFileNotFoundException(id);
        }

        Path reportFile = sessionFileStore.find(id, FileSlot.REPORT)
            .orElseThrow(() -> new ReportFileNotFoundException(id));

        try (InputStream reportInputStream = new BufferedInputStream(Files.newInputStream(reportFile))) {
            return Optional.ofNullable(reportSerializer.read(reportInputStream))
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
            SessionAnalysisResult analysisResult = SessionAnalysis.parse(sessionId, originalFilename, stagedLogFile, configuration);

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

    private SessionResponse saveReportAndUpdateSession(Session session, String name, SessionAnalysisResult analysisResult) {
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
            StorageFailedException failure = new StorageFailedException(sessionId, ioException);
            markFailed(session, failure);
            throw failure;
        }

        Session updatedSession = session.copy(
            name,
            Session.State.DONE,
            analysisResult.status(),
            reportFileSize
        );

        Session updated = sessionRepository.update(updatedSession)
            .orElseThrow(() -> {
                deleteSessionFiles(sessionId);
                return new SessionNotFoundException(sessionId);
            });

        return new SessionResponse(updated);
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

    private static String sanitizeParseErrorMessage(String parseErrorMessage, Path stagedLogFile, String originalFilename) {
        if (parseErrorMessage == null || parseErrorMessage.isBlank()) return "Log could not be analyzed";

        if (stagedLogFile != null) {
            String displayFilename = originalFilename == null || originalFilename.isBlank() ? "uploaded log" : originalFilename;
            parseErrorMessage = parseErrorMessage.replace(stagedLogFile.toString(), displayFilename);

        }
        return parseErrorMessage;
    }
}

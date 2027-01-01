package com.observe.domain.session;

import com.observe.domain.compiled_methods.model.CompiledMethodInfo;
import com.observe.domain.compiled_methods.model.CompiledMethodsInfo;
import com.observe.domain.compiled_methods.repository.CompiledMethodRepository;
import com.observe.domain.jitlog.AnalysisReport;
import com.observe.domain.jitlog.JitLogFormat;
import com.observe.domain.jitlog.JitLogParser;
import com.observe.domain.session.dto.SessionResponse;
import com.observe.domain.session.model.Session;
import com.observe.domain.session.repository.SessionRepository;
import com.observe.exception.InvalidLogFileException;
import com.observe.exception.SessionNotFoundException;
import com.observe.exception.SessionParseException;
import com.observe.exception.StorageFailedException;
import com.observe.shared.transaction.TransactionManager;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.List;
import java.util.UUID;

@Slf4j
@RequiredArgsConstructor
public class SessionUploadPipeline {

    @NonNull
    private final SessionReportStore sessionReportStore;

    @NonNull
    private final SessionRepository sessionRepository;

    @NonNull
    private final CompiledMethodRepository compiledMethodRepository;

    @NonNull
    private final TransactionManager transactionManager;

    @NonNull
    private final JitLogParser jitLogParser;

    public static Path temporaryUploadDirectory() {
        return Path.of(System.getProperty("java.io.tmpdir"), "jit-observ-uploads");
    }

    public SessionResponse processUpload(Session session, InputStream logStream, String originalFilename, JitLogFormat format) {
        String sessionId = session.getId().toString();
        Path stagedLogFile = null;

        try {
            stagedLogFile = stageUploadedLogFile(session, logStream);
            JitLogParser.Result result = jitLogParser.parse(sessionId, originalFilename, stagedLogFile, format);

            return completeUpload(session, result);
        } catch (SessionParseException e) {
            throw failSession(session, classifyParseFailure(sessionId, e));
        } catch (StorageFailedException e) {
            throw e;
        } catch (SessionNotFoundException e) {
            deleteSessionFiles(sessionId);
            throw e;
        } catch (RuntimeException e) {
            log.error("Unexpected unpredicted exception during upload: sessionId={}, type={}, message={}",
                sessionId, e.getClass().getName(), e.getMessage(), e);
            throw failSession(session, e);
        } finally {
            deleteTemporaryFile(stagedLogFile);
        }
    }

    private Path stageUploadedLogFile(Session session, InputStream logStream) {
        String sessionId = session.getId().toString();
        Path dir = temporaryUploadDirectory();
        Path staged = null;

        try {
            Files.createDirectories(dir);
            staged = Files.createTempFile(dir, "upload-", ".log");
            Files.copy(logStream, staged, StandardCopyOption.REPLACE_EXISTING);

            return staged;
        } catch (IOException e) {
            deleteTemporaryFile(staged);
            log.error("Failed to stage upload [STORAGE_ERROR]: sessionId={}", sessionId, e);
            throw failSession(session, new StorageFailedException(sessionId, e));
        }
    }

    private SessionResponse completeUpload(Session session, JitLogParser.Result result) {
        String sessionId = session.getId().toString();
        long reportSize = writeReport(session, result.report());

        Session updatedSession = session.copy(
            session.getName(),
            Session.State.DONE,
            deriveStatus(result.report()),
            reportSize,
            result.classLocations()
        );

        Session updated = transactionManager.execute(() -> {
            persistCompiledMethods(sessionId, result.compiledMethods());
            return sessionRepository.update(updatedSession)
                .orElseThrow(() -> new SessionNotFoundException(sessionId));
        });
        return new SessionResponse(updated);
    }

    private long writeReport(Session session, AnalysisReport report) {
        String sessionId = session.getId().toString();

        try {
            return sessionReportStore.write(sessionId, report);
        } catch (IOException e) {
            log.error("Failed to serialise report [STORAGE_ERROR]: sessionId={}", sessionId, e);
            throw failSession(session, new StorageFailedException(sessionId, e));
        }
    }

    private Session.Status deriveStatus(AnalysisReport report) {
        return report.getParserInfo().getWarnings().isEmpty() ? Session.Status.OK : Session.Status.WARN;
    }

    private RuntimeException classifyParseFailure(String sessionId, SessionParseException e) {
        return switch (e.kind()) {
            case STORAGE_ERROR -> {
                log.error("Failed to parse session [STORAGE_ERROR]: sessionId={}", sessionId, e);
                yield new StorageFailedException(sessionId, e);
            }
            case INVALID_INPUT, PARSE_FAILURE -> {
                log.error("Failed to parse session [INVALID_LOG]: sessionId={}", sessionId, e);
                yield new InvalidLogFileException(sessionId, e.getMessage());
            }
        };
    }

    private RuntimeException failSession(Session session, RuntimeException cause) {
        deleteSessionFiles(session.getId().toString());
        markSessionFailed(session, cause);
        return cause;
    }

    private void persistCompiledMethods(String sessionId, CompiledMethodsInfo compiledMethods) {
        if (compiledMethods == null || compiledMethods.getMethods().isEmpty()) {
            return;
        }

        List<CompiledMethodInfo> methods = compiledMethods.getMethods();
        UUID id = UUID.fromString(sessionId);
        methods.forEach(method -> method.setSessionId(id));

        compiledMethodRepository.saveAll(id, methods);
    }

    private void markSessionFailed(Session session, Throwable primaryFailure) {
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
            log.error("Failed to delete temporary upload file [STORAGE_ERROR]: temporaryFile={}", temporaryFile, exception);
        }
    }
}
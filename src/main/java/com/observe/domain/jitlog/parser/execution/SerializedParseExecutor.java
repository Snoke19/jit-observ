package com.observe.domain.jitlog.parser.execution;

import com.chrisnewland.jitwatch.parser.ILogParser;
import com.observe.domain.jitlog.parser.JitLogFormat;
import com.observe.domain.jitlog.parser.ParsedSession;
import com.observe.domain.jitlog.parser.classpath.ClassLocationConfigurer;
import com.observe.exception.SessionParseException;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;

import static com.observe.exception.SessionParseException.Kind.PARSE_FAILURE;
import static com.observe.exception.SessionParseException.Kind.STORAGE_ERROR;

/**
 * Serializes JITWatch parsing process-wide through
 * {@link JitWatchProcessLock}. Parsing resets the static {@code SourceMapper},
 * replaces the static {@code ClassUtil} class loader and overwrites/reads
 * {@code HotSpotLogParser}'s static architecture field; bytecode loading shares
 * the same lock because it uses the same static state.
 *
 * <p>Classpath/source resolution, report extraction, DTO mapping and status
 * computation operate on already-parsed, per-session state and may run
 * concurrently across sessions. Bytecode loading is the exception: it goes
 * through {@link JitWatchProcessLock} around the actual JITWatch call, without
 * serializing the surrounding extraction work.</p>
 */
@Slf4j
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class SerializedParseExecutor {

    public static ParsedSession run(String sessionId,
                                    JitLogFormat format,
                                    Path logFile,
                                    String logDisplayName) throws SessionParseException {

        ClassLocationConfigurer.ResolvedLocations locations = ClassLocationConfigurer.configure(logFile, logDisplayName);

        JitWatchEventCollector collected = new JitWatchEventCollector();
        ILogParser parser = JitWatchParserFactory.create(format, collected);
        parser.getConfig().setClassLocations(new ArrayList<>(locations.classLocations()));

        log.info("Session analysis configuration: id={}, format={}, classes={}", sessionId, format.displayName(), locations.classLocations());

        try {
            JitWatchProcessLock.run(() -> {
                try {
                    parser.processLogFile(logFile.toFile(), collected);
                } catch (IOException e) {
                    throw new WrappedIOException(e);
                }
            });
        } catch (WrappedIOException e) {
            throw new SessionParseException(STORAGE_ERROR, "Could not read the log file while parsing " + logDisplayName, e.getCause());
        } catch (UnsupportedClassVersionError e) {
            throw new SessionParseException(PARSE_FAILURE, "A class file referenced by " + logDisplayName + " was compiled for a newer Java version than this server runs", e);
        } catch (RuntimeException e) {
            throw new SessionParseException(PARSE_FAILURE, "JITWatch could not parse " + logDisplayName, e);
        }

        if (parser.hasParseError() || !collected.parseErrors().isEmpty()) {
            String detail = collected.parseErrors().isEmpty() ? "JITWatch reported a parse error" : collected.parseErrors().get(0);
            throw new SessionParseException(PARSE_FAILURE, "Invalid JIT log (" + logDisplayName + "): " + detail);
        }

        return new ParsedSession(sessionId, logDisplayName, format, parser, collected, locations);
    }

    private static final class WrappedIOException extends RuntimeException {
        private WrappedIOException(IOException cause) {
            super(cause);
        }
    }
}

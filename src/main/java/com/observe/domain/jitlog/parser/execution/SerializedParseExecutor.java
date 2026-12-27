package com.observe.domain.jitlog.parser.execution;

import com.chrisnewland.jitwatch.parser.ILogParser;
import com.observe.domain.jitlog.parser.JitLogAnalyzer;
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
 * Owns the one piece of JITWatch 1.7.0 that is genuinely process-global:
 * {@code HotSpotLogParser} holds a private static {@code Architecture} field
 * that {@code handleVmVersion} overwrites from every parsed log and that
 * assembly parsing of the same log reads back. Two concurrent parses would
 * race on that field (one log's architecture applied to the other log's
 * assembly), so the JITWatch call itself — construction through
 * {@code processLogFile} — is serialized process-wide here.
 *
 * <p>Nothing else needs this lock: classpath/source resolution, report
 * extraction and status computation operate on already-parsed, per-call state
 * and may run concurrently across sessions. Keeping those outside the lock is
 * the whole point of this class existing separately from
 * {@link JitLogAnalyzer}.</p>
 */
@Slf4j
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class SerializedParseExecutor {

    private static final Object PARSE_LOCK = new Object();

    public static ParsedSession run(String sessionId,
                                    JitLogFormat format,
                                    Path logFile,
                                    String logDisplayName) throws SessionParseException {

        ClassLocationConfigurer.ResolvedLocations locations = ClassLocationConfigurer.configure(logFile, logDisplayName);

        JitWatchEventCollector collected = new JitWatchEventCollector();
        ILogParser parser = JitWatchParserFactory.create(format, collected);
        parser.getConfig().setClassLocations(new ArrayList<>(locations.classLocations()));

        log.info("Session analysis configuration: id={}, format={}, classes={}", sessionId, format.displayName(), locations.classLocations());

        synchronized (PARSE_LOCK) {
            try {
                parser.processLogFile(logFile.toFile(), collected);
            } catch (IOException e) {
                throw new SessionParseException(STORAGE_ERROR, "Could not read the log file while parsing " + logDisplayName, e);
            } catch (UnsupportedClassVersionError e) {
                throw new SessionParseException(PARSE_FAILURE, "A class file referenced by " + logDisplayName + " was compiled for a newer Java version than this server runs", e);
            } catch (RuntimeException e) {
                throw new SessionParseException(PARSE_FAILURE, "JITWatch could not parse " + logDisplayName, e);
            }

            if (parser.hasParseError() || !collected.parseErrors().isEmpty()) {
                String detail = collected.parseErrors().isEmpty() ? "JITWatch reported a parse error" : collected.parseErrors().get(0);
                throw new SessionParseException(PARSE_FAILURE, "Invalid JIT log (" + logDisplayName + "): " + detail);
            }
        }

        return new ParsedSession(sessionId, logDisplayName, format, parser, collected, locations);
    }
}
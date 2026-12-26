package com.observe.domain.jitlog.parser;

import com.chrisnewland.jitwatch.parser.ILogParser;
import com.observe.exception.SessionParseException;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import java.io.IOException;
import java.nio.file.Path;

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
 * {@link JitLogAnalysis}.</p>
 */
@Slf4j
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class JitLogParseRunner {

    private static final Object PARSE_LOCK = new Object();

    public static ParsedLog run(String sessionId,
                                JitLogFormat format,
                                Path logFile,
                                ParseConfiguration configuration,
                                String logDisplayName) throws SessionParseException {
        ParseCollector collected = new ParseCollector();
        ILogParser parser = JitLogParserFactory.create(format, collected);
        ParserConfigurer.ResolvedLocations locations =
            ParserConfigurer.configure(parser, logFile, configuration, logDisplayName);

        log.info("Session analysis configuration: id={}, format={}, classes={}, sources={}",
            sessionId, format.displayName(), locations.classLocations(), locations.sourceLocations());

        // HotSpotLogParser stores Architecture in a private static field overwritten by
        // handleVmVersion and read back during assembly parsing, so processLogFile must be serialized.
        synchronized (PARSE_LOCK) {
            try {
                parser.processLogFile(logFile.toFile(), collected);
            } catch (IOException e) {
                throw new SessionParseException(
                    STORAGE_ERROR,
                    "Could not read the log file while parsing " + logDisplayName,
                    e
                );
            } catch (UnsupportedClassVersionError e) {
                throw new SessionParseException(
                    PARSE_FAILURE,
                    "A class file referenced by " + logDisplayName + " was compiled for a newer Java version than this server runs",
                    e
                );
            }
        }

        return new ParsedLog(parser, collected, locations);
    }

    public record ParsedLog(ILogParser parser,
                            ParseCollector collected,
                            ParserConfigurer.ResolvedLocations locations) {
    }
}
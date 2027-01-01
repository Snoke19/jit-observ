package com.observe.infrastructure.jitlog.parser.execution;

import com.chrisnewland.jitwatch.parser.ILogParser;
import com.observe.domain.jitlog.JitLogFormat;
import com.observe.exception.SessionParseException;
import com.observe.infrastructure.jitlog.extract.props.classpath.ClassLocationConfigurer;
import com.observe.infrastructure.jitlog.extract.props.classpath.ClassLocations;
import com.observe.infrastructure.jitlog.parser.ParsedSession;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;

import static com.observe.exception.SessionParseException.Kind.PARSE_FAILURE;
import static com.observe.exception.SessionParseException.Kind.STORAGE_ERROR;

@Slf4j
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class SerializedParseExecutor {

    public static ParsedSession run(String sessionId,
                                    JitLogFormat format,
                                    Path logFile,
                                    String logDisplayName,
                                    ClassLocationConfigurer.Configured configured) throws SessionParseException {

        ClassLocations locations = configured.locations();
        JitWatchEventCollector collected = new JitWatchEventCollector();
        ILogParser parser = JitWatchParserFactory.create(format, collected);
        parser.getConfig().setClassLocations(new ArrayList<>(locations.classLocations()));

        log.info("Session analysis configuration: id={}, format={}, classLocationCount={}",
            sessionId, format.displayName(), locations.classLocations().size());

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
            throw new SessionParseException(PARSE_FAILURE, "A class file referenced by " + logDisplayName +
                " was compiled for a newer Java version than this server runs", e);
        } catch (RuntimeException e) {
            throw new SessionParseException(PARSE_FAILURE, "JITWatch could not parse " + logDisplayName, e);
        }

        return new ParsedSession(
            sessionId,
            collected.isParseCompleted(),
            logDisplayName,
            format,
            new ParsedSession.ParseResults(parser, logFile, collected.snapshot(), locations, configured.jvmLogHeader())
        );
    }

    private static final class WrappedIOException extends RuntimeException {
        private WrappedIOException(IOException cause) {
            super(cause);
        }
    }
}

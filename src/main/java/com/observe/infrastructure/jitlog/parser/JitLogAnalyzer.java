package com.observe.infrastructure.jitlog.parser;

import com.observe.domain.jitlog.extract.info.ParserInfo;
import com.observe.domain.jitlog.parser.JitLogAnalysis;
import com.observe.domain.jitlog.parser.JitLogFormat;
import com.observe.domain.session.model.Session;
import com.observe.exception.SessionParseException;
import com.observe.infrastructure.jitlog.parser.execution.SerializedParseExecutor;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import java.nio.file.Path;
import java.util.Objects;

import static com.observe.exception.SessionParseException.Kind.STORAGE_ERROR;

@Slf4j
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class JitLogAnalyzer {

    public static JitLogAnalysis.Result parse(String sessionId, String logDisplayName, Path logFile, JitLogFormat format) throws SessionParseException {
        validateInputs(sessionId, logDisplayName, logFile, format);

        Path input = resolveInputPath(logFile, logDisplayName);

        ParsedSession parsedSession = SerializedParseExecutor.run(sessionId, format, input, logDisplayName);
        AnalysisReportFactory.Built built = AnalysisReportFactory.build(parsedSession);

        Session.Status status = computeStatus(built.report().getParserInfo());
        logResult(sessionId, logDisplayName, status, built.report().getParserInfo(), parsedSession);

        return new JitLogAnalysis.Result(status, built.report(), built.compiledMethods());
    }

    private static void validateInputs(String sessionId, String logDisplayName, Path logFile, JitLogFormat format) {
        Objects.requireNonNull(sessionId, "sessionId");
        Objects.requireNonNull(logDisplayName, "logDisplayName");
        Objects.requireNonNull(logFile, "logFile");
        Objects.requireNonNull(format, "format");
        if (sessionId.isBlank()) throw new IllegalArgumentException("session id is blank");
    }

    private static Path resolveInputPath(Path logFile, String logDisplayName) throws SessionParseException {
        Path input = logFile.toAbsolutePath().normalize();
        if (!JitLogPaths.isFile(input)) {
            throw new SessionParseException(STORAGE_ERROR, "The staged log file for " + logDisplayName + " is not readable");
        }
        return input;
    }

    private static Session.Status computeStatus(ParserInfo info) {
        return info.getWarnings().isEmpty() ? Session.Status.OK : Session.Status.WARN;
    }

    private static void logResult(String sessionId, String logDisplayName, Session.Status status,
                                  ParserInfo info, ParsedSession parsedSession) {
        log.info("Session parsed: id={}, name={}, status={}, warning={}, jdk={}, " +
                "lines=[header={}, classLoader={}, compilation={}, assembly={}], configuredClasses={}",
            sessionId, logDisplayName, status, info.getWarnings(), info.getJdkMajorVersion(),
            info.getHeaderLines(), info.getClassLoaderLines(), info.getCompilationLines(), info.getAssemblyLines(),
            parsedSession.results().locations().classLocations().size());
    }
}

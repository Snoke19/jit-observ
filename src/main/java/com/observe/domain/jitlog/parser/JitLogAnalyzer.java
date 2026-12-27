package com.observe.domain.jitlog.parser;

import com.observe.domain.jitlog.extract.info.ParserInfo;
import com.observe.domain.jitlog.parser.execution.SerializedParseExecutor;
import com.observe.domain.jitlog.util.ReadablePaths;
import com.observe.domain.session.model.Session;
import com.observe.exception.SessionParseException;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import java.nio.file.Path;
import java.util.Objects;

import static com.observe.exception.SessionParseException.Kind.STORAGE_ERROR;

@Slf4j
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class JitLogAnalyzer {

    public static JitLogAnalysisResult parse(String sessionId, String logDisplayName, Path logFile, JitLogFormat format) throws SessionParseException {

        Objects.requireNonNull(sessionId, "sessionId");
        Objects.requireNonNull(logDisplayName, "logDisplayName");
        Objects.requireNonNull(logFile, "logFile");
        Objects.requireNonNull(format, "format");
        if (sessionId.isBlank()) throw new IllegalArgumentException("session id is blank");

        Path input = logFile.toAbsolutePath().normalize();
        if (!ReadablePaths.isFile(input)) {
            throw new SessionParseException(STORAGE_ERROR, "The staged log file for " + logDisplayName + " is not readable");
        }

        ParsedSession parsedSession = SerializedParseExecutor.run(sessionId, format, input, logDisplayName);
        AnalysisReportFactory.Built built = AnalysisReportFactory.build(parsedSession);

        ParserInfo info = built.report().getParserInfo();
        Session.Status status = info.getWarnings().isEmpty() ? Session.Status.OK : Session.Status.WARN;

        log.info("Session parsed: id={}, name={}, status={}, warning={}, jdk={}, " +
                "lines=[header={}, classLoader={}, compilation={}, assembly={}], configuredClasses={}",
            sessionId, logDisplayName, status, info.getWarnings(), info.getJdkMajorVersion(),
            info.getHeaderLines(), info.getClassLoaderLines(), info.getCompilationLines(), info.getAssemblyLines(),
            parsedSession.locations().classLocations().size());

        return new JitLogAnalysisResult(status, built.report(), built.compiledMethods());
    }

    public record JitLogAnalysisResult(Session.Status status,
                                       AnalysisReport report,
                                       com.observe.domain.compiled_methods.model.CompiledMethodsInfo compiledMethods) {
    }
}

package com.observe.infrastructure.jitlog.parser;

import com.observe.domain.jitlog.JitLogFormat;
import com.observe.domain.jitlog.JitLogParser;
import com.observe.domain.jitlog.ParserInfo;
import com.observe.domain.session.model.Session;
import com.observe.exception.SessionParseException;
import com.observe.infrastructure.jitlog.extract.props.classpath.ClassLocationConfigurer;
import com.observe.infrastructure.jitlog.parser.execution.SerializedParseExecutor;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import java.nio.file.Path;
import java.util.List;
import java.util.Objects;

import static com.observe.exception.SessionParseException.Kind.STORAGE_ERROR;

@Slf4j
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class JitLogAnalyzer {

    public static JitLogParser.Result analyze(String sessionId, String logDisplayName, Path logFile, JitLogFormat format) throws SessionParseException {
        validateInputs(sessionId, logDisplayName, logFile, format);

        Path resolvedLogFile = resolveInputPath(logFile, logDisplayName);
        ClassLocationConfigurer.Configured classpathConfiguration = ClassLocationConfigurer.configureWithHeader(resolvedLogFile, logDisplayName);

        ParsedSession parsedSession = SerializedParseExecutor.execute(sessionId, format, resolvedLogFile, logDisplayName, classpathConfiguration);
        AnalysisReportAssembler.AnalysisOutcome analysisOutcome = AnalysisReportAssembler.assemble(parsedSession);

        logParseOutcome(sessionId, logDisplayName, analysisOutcome.report().getParserInfo(), parsedSession);

        List<String> classLocations = List.copyOf(parsedSession.parserOutputs().locations().classLocations());
        return new JitLogParser.Result(analysisOutcome.report(), analysisOutcome.compiledMethods(), classLocations);
    }

    private static void validateInputs(String sessionId, String logDisplayName, Path logFile, JitLogFormat format) {
        Objects.requireNonNull(sessionId, "sessionId");
        Objects.requireNonNull(logDisplayName, "logDisplayName");
        Objects.requireNonNull(logFile, "logFile");
        Objects.requireNonNull(format, "format");
        if (sessionId.isBlank()) throw new IllegalArgumentException("session id is blank");
    }

    private static Path resolveInputPath(Path logFile, String logDisplayName) throws SessionParseException {
        Path resolved = logFile.toAbsolutePath().normalize();
        if (!JitLogPaths.isFile(resolved)) {
            throw new SessionParseException(STORAGE_ERROR, "The staged log file for " + logDisplayName + " is not readable");
        }
        return resolved;
    }

    private static void logParseOutcome(String sessionId, String logDisplayName, ParserInfo info, ParsedSession parsedSession) {
        Session.Status status = info.getWarnings().isEmpty() ? Session.Status.OK : Session.Status.WARN;
        log.info("Session parsed: id={}, name={}, status={}, warning={}, lines=[header={}, classLoader={}, " +
                "compilation={}, assembly={}], configuredClasses={}",
            sessionId,
            logDisplayName,
            status,
            info.getWarnings(),
            info.getHeaderLines(),
            info.getClassLoaderLines(),
            info.getCompilationLines(),
            info.getAssemblyLines(),
            parsedSession.parserOutputs().locations().classLocations().size()
        );
    }
}

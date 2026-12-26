package com.observe.domain.jitlog.parser;

import com.observe.domain.compiled_methods.model.CompiledMethodsInfo;
import com.observe.domain.jitlog.extract.cache.CodeCacheEventsExtractor;
import com.observe.domain.jitlog.extract.info.ParserInfo;
import com.observe.domain.jitlog.extract.info.ParserInfoExtractor;
import com.observe.domain.jitlog.extract.methods.CompiledMethodsExtractor;
import com.observe.domain.session.model.Session;
import com.observe.exception.SessionParseException;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashSet;
import java.util.Objects;
import java.util.Set;

import static com.observe.exception.SessionParseException.Kind.STORAGE_ERROR;

/**
 * Orchestrates one session's log analysis: delegates the actual JITWatch
 * parse to {@link JitLogParseRunner} (the only piece that needs process-wide
 * serialization), then builds the report and derives session status outside
 * that lock.
 */
@Slf4j
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class JitLogAnalysis {

    public static JitLogAnalysisResult parse(String sessionId,
                                             String logDisplayName,
                                             Path logFile,
                                             ParseConfiguration configuration) throws SessionParseException {
        Objects.requireNonNull(sessionId, "sessionId");
        Objects.requireNonNull(logDisplayName, "logDisplayName");
        Objects.requireNonNull(logFile, "logFile");
        Objects.requireNonNull(configuration, "configuration");
        if (sessionId.isBlank()) {
            throw new IllegalArgumentException("session id is blank");
        }

        Path input = logFile.toAbsolutePath().normalize();
        if (!Files.isRegularFile(input) || !Files.isReadable(input)) {
            throw new SessionParseException(STORAGE_ERROR, "The staged log file for " + logDisplayName + " is not readable");
        }

        JitLogFormat format = configuration.jitLogFormat();
        JitLogParseRunner.ParsedLog parsed = JitLogParseRunner.run(sessionId, format, input, configuration, logDisplayName);

        CompiledMethodsInfo methods = new CompiledMethodsExtractor(parsed.parser()).buildCompiledMethods();
        AnalysisReport report = AnalysisReportFactory.build(
            logDisplayName,
            new ParserInfoExtractor(parsed.parser(), format),
            new CodeCacheEventsExtractor(parsed.parser()),
            parsed.collected(),
            parsed.locations(),
            methods
        );

        ParserInfo info = report.getParserInfo();
        String warning = computeWarning(info);
        boolean reportedError = info.isHasParseError() || !info.getParseErrors().isEmpty();
        Session.Status status = reportedError ? Session.Status.ERROR : (warning == null ? Session.Status.OK : Session.Status.WARN);

        log.info("Session parsed: id={}, " +
                "name={}, " +
                "status={}, " +
                "warning={}, " +
                "jdk={}, " +
                "lines=[header={}, " +
                "classLoader={}, " +
                "compilation={}, " +
                "assembly={}], " +
                "configuredClasses={}",
            sessionId, logDisplayName, status, warning, info.getJdkMajorVersion(),
            info.getHeaderLines(), info.getClassLoaderLines(), info.getCompilationLines(), info.getAssemblyLines(),
            parsed.locations().classLocations().size());

        return new JitLogAnalysisResult(status, report, methods);
    }

    private static String computeWarning(ParserInfo info) {
        Set<String> warnings = new LinkedHashSet<>(info.getConfigurationWarnings());
        if (info.isHiddenClassWarningNeeded()) {
            String message = info.getHiddenClassWarning();
            warnings.add(message == null || message.isBlank() ? "Hidden/dynamic class files could not be located." : message);
        }

        int parserWarnings = info.getParserWarnings().size();
        if (parserWarnings > 0) {
            warnings.add("Parser reported " + parserWarnings + " warning(s); inspect session diagnostics for details.");
        }

        return warnings.isEmpty() ? null : String.join(System.lineSeparator(), warnings);
    }

    public record JitLogAnalysisResult(Session.Status status,
                                       AnalysisReport report,
                                       CompiledMethodsInfo compiledMethods) {
    }
}

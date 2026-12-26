package com.observe.domain.jitlog.parser;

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
            throw new SessionParseException(SessionParseException.Kind.STORAGE_ERROR,
                "The staged log file for " + logDisplayName + " is not readable");
        }

        JitLogFormat format = configuration.jitLogFormat();
        JitLogParseRunner.ParsedLog parsed = JitLogParseRunner.run(sessionId, format, input, configuration, logDisplayName);

        AnalysisReportFactory factory = AnalysisReportFactory.builder()
            .parserInfoExtractor(new ParserInfoExtractor(parsed.parser(), format))
            .compiledMethodsExtractor(new CompiledMethodsExtractor(parsed.parser()))
            .codeCacheEventsExtractor(new CodeCacheEventsExtractor(parsed.parser()))
            .logFile(logDisplayName)
            .collected(parsed.collected())
            .configuredLocations(parsed.locations())
            .build();

        AnalysisReport report = factory.analysisReport();
        AnalysisReportFactory.CompiledMethodsReport compiledMethodsReport = factory.compiledMethodsReport();

        ParserInfo info = report.getParserInfo();
        String warning = computeWarning(info);
        boolean reportedError = info.isHasParseError() || !info.getParseErrors().isEmpty();
        Session.Status status = reportedError ? Session.Status.ERROR : (warning == null ? Session.Status.OK : Session.Status.WARN);

        log.info("Session parsed: id={}, name={}, status={}, warning={}, jdk={}, lines=[header={}, classLoader={}, " +
                "compilation={}, assembly={}], configuredLocations=[classes={}, sources={}]",
            sessionId, logDisplayName, status, warning, info.getJdkMajorVersion(),
            info.getHeaderLines(), info.getClassLoaderLines(), info.getCompilationLines(), info.getAssemblyLines(),
            parsed.locations().classLocations().size(), parsed.locations().sourceLocations().size());

        return new JitLogAnalysisResult(status, report, compiledMethodsReport);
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
                                       AnalysisReportFactory.CompiledMethodsReport compiledMethodsReport) {
    }
}

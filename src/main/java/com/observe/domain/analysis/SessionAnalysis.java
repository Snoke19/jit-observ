package com.observe.domain.analysis;

import com.chrisnewland.jitwatch.parser.ILogParser;
import com.observe.domain.analysis.model.AnalysisReport;
import com.observe.domain.analysis.model.ParserInfo;
import com.observe.domain.analysis.parser.LogFormat;
import com.observe.domain.analysis.parser.ParseCollector;
import com.observe.domain.analysis.parser.ParserFactory;
import com.observe.domain.analysis.parser.configuration.ParseConfiguration;
import com.observe.domain.analysis.parser.configuration.ParserConfigurer;
import com.observe.domain.analysis.report.AnalysisReportFactory;
import com.observe.domain.analysis.report.methods.CompiledMethodsExtractor;
import com.observe.domain.analysis.report.parserinfo.ParserInfoExtractor;
import com.observe.domain.session.model.Session;
import com.observe.exception.SessionParseException;
import lombok.extern.slf4j.Slf4j;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashSet;
import java.util.Set;

@Slf4j
public final class SessionAnalysis {

    private SessionAnalysis() {
    }

    /**
     * Parses the staged log with the request-supplied configuration. There is
     * deliberately no configuration-free overload: every parsing operation
     * receives its own {@link ParseConfiguration} explicitly, so nothing is
     * read from a global properties file and concurrent requests cannot share
     * or overwrite each other's configuration.
     *
     * <p><strong>Synchronized on purpose.</strong> Although each invocation
     * gets its own {@link ParseCollector}, {@link ILogParser} and
     * configuration, JITWatch 1.7.0 carries shared mutable state across
     * parser instances: {@code HotSpotLogParser} holds a private static
     * {@code Architecture} field that {@code handleVmVersion} overwrites from
     * every parsed log and that assembly parsing of the same log reads back.
     * Two concurrent parses would race on that field (one log's architecture
     * applied to the other log's assembly), so parsing is serialized
     * process-wide. JITWatch 1.7.0 also exposes no automatic log-format
     * detection - the format comes from the request via
     * {@link ParseConfiguration#getLogFormat()}.
     */
    public static synchronized SessionAnalysisResult parse(String sessionId,
                                                           String name,
                                                           Path logFile,
                                                           ParseConfiguration configuration) throws SessionParseException {
        if (sessionId == null || sessionId.isBlank()) {
            throw new SessionParseException("session id is null or blank");
        }

        if (configuration == null) {
            throw new SessionParseException("configuration is null");
        }

        if (logFile == null) {
            throw new SessionParseException("logFile is null");
        }

        Path input = logFile.toAbsolutePath().normalize();
        if (!Files.isRegularFile(input) || !Files.isReadable(input)) {
            throw new SessionParseException("Log file is not a readable regular file: " + input);
        }

        ParseCollector collected = new ParseCollector();
        LogFormat format = configuration.getLogFormat();
        ParserConfigurer.ResolvedLocations locations;

        final AnalysisReport report;
        try {
            ILogParser parser = ParserFactory.create(format, collected);
            locations = ParserConfigurer.configure(parser, input, configuration);

            log.info("Session analysis configuration: id={}, format={}, classes={}, sources={}",
                sessionId, format.displayName(), locations.classLocations(), locations.sourceLocations());
            for (String warning : locations.warnings()) {
                log.warn("Session configuration warning: id={}, warning={}", sessionId, warning);
            }

            parser.processLogFile(input.toFile(), collected);

            AnalysisReportFactory factory = AnalysisReportFactory.builder()
                .parserInfoExtractor(new ParserInfoExtractor(parser, format))
                .compiledMethodsExtractor(new CompiledMethodsExtractor(parser))
                .logFile(name)
                .collected(collected)
                .configuredLocations(locations)
                .build();

            report = factory.analysisReport();

        } catch (Exception | LinkageError e) {
            // LinkageError, not Exception: a class file in the configured locations
            // that is newer than this JVM fails class loading with
            // UnsupportedClassVersionError, which would otherwise escape every
            // handler below and leave the session in RUNNING.
            throw new SessionParseException("Failed to parse/build report for " + input, e);
        }

        ParserInfo info = report.getParserInfo();
        String warning = computeWarning(info);
        boolean reportedError = info.isHasParseError() || !info.getParseErrors().isEmpty();
        Session.Status status = reportedError ? Session.Status.ERROR : (warning == null ? Session.Status.OK : Session.Status.WARN);

        log.info("Session parsed: id={}, name={}, status={}, warning={}, jdk={}, lines=[header={}, classLoader={}, " +
                "compilation={}, assembly={}], configuredLocations=[classes={}, sources={}]",
            sessionId,
            name,
            status,
            warning,
            info.getJdkMajorVersion(),
            info.getHeaderLines(),
            info.getClassLoaderLines(),
            info.getCompilationLines(),
            info.getAssemblyLines(),
            locations.classLocations().size(),
            locations.sourceLocations().size()
        );

        return new SessionAnalysisResult(status, report);
    }

    /**
     * Combines everything that warrants a WARN status, read exclusively from
     * the finished {@link ParserInfo} so the status always agrees with the
     * diagnostics the report exposes: the configuration warnings — currently
     * no class locations configured, or JDK sources requested but not
     * resolvable —, the hidden-class warning and the count of the parser's
     * non-fatal diagnostic entries. Merely unrequested source locations do
     * not warn: source lookup is opt-in. Message text is never inspected to
     * classify severity.
     */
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
}

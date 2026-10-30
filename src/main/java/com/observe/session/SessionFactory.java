package com.observe.session;

import com.chrisnewland.jitwatch.parser.ILogParser;
import com.observe.analysis.model.ParserInfo;
import com.observe.analysis.parser.LogFormat;
import com.observe.analysis.parser.ParseCollector;
import com.observe.analysis.parser.ParserFactory;
import com.observe.analysis.report.JitReportBuilder;
import com.observe.analysis.report.ReportRunner;
import com.observe.analysis.report.ReportRunnerFactory;
import com.observe.session.model.Session;
import lombok.extern.slf4j.Slf4j;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

@Slf4j
public final class SessionFactory {

    private SessionFactory() {
    }

    public static ParsedSession parse(String id, String name, Path logFile) throws SessionParseException {
        try {
            return parse(id, name, logFile, SessionAnalysisConfiguration.loadDefaults());
        } catch (Exception e) {
            throw new SessionParseException("Failed to load session analysis configuration", e);
        }
    }

    public static synchronized ParsedSession parse(String id,
                                                   String name,
                                                   Path logFile,
                                                   SessionAnalysisConfiguration configuration) throws SessionParseException {
        if (id == null || id.isBlank()) {
            throw new SessionParseException("session id is null or blank");
        }

        if (logFile == null) {
            throw new SessionParseException("logFile is null");
        }

        Path input = logFile.toAbsolutePath().normalize();
        if (!Files.isRegularFile(input) || !Files.isReadable(input)) {
            throw new SessionParseException("Log file is not a readable regular file: " + input);
        }

        ParseCollector collected = new ParseCollector();
        ILogParser parser = ParserFactory.create(LogFormat.HOTSPOT, collected);
        SessionParserConfigurer.ResolvedLocations locations = SessionParserConfigurer.configure(parser, input, configuration);

        log.info("Session analysis configuration: id={}, classes={}, sources={}", id, locations.classLocations(), locations.sourceLocations());
        for (String warning : locations.warnings()) {
            log.warn("Session configuration warning: id={}, warning={}", id, warning);
        }

        final ReportRunner report;
        try {
            parser.processLogFile(input.toFile(), collected);
            report = new ReportRunnerFactory(new JitReportBuilder(parser), name, collected).build();
        } catch (Exception e) {
            throw new SessionParseException("Failed to parse/build report for " + input, e);
        }

        ParserInfo info = report.parserInfo();
        String warning = computeWarning(info, locations.warnings(), collected.messages());
        boolean reportedError = info.isHasParseError() || !collected.errors().isEmpty() || !info.getParseErrors().isEmpty();
        Session.Status status = reportedError ? Session.Status.ERROR : (warning == null ? Session.Status.OK : Session.Status.WARN);

        log.info("Session parsed: id={}, name={}, status={}, warning={}, jdk={}, lines=[header={}, classLoader={}, " +
                "compilation={}, assembly={}], configuredLocations=[classes={}, sources={}]",
            id,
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

        Session session = Session.builder()
            .id(id)
            .name(name)
            .loadedAt(Instant.now())
            .state(Session.State.DONE)
            .status(status)
            .build();

        return new ParsedSession(session, report, warning);
    }

    private static String computeWarning(ParserInfo info, List<String> configurationWarnings, List<String> messages) {
        Set<String> warnings = new LinkedHashSet<>(configurationWarnings);
        if (info.isHiddenClassWarningNeeded()) {
            String message = info.getHiddenClassWarning();
            warnings.add(message == null || message.isBlank() ? "Hidden/dynamic class files could not be located." : message);
        }

        long errorEntries = messages.stream().filter(message -> message != null && message.startsWith("ERR:")).count();
        if (errorEntries > 0) {
            warnings.add("Parser reported " + errorEntries + " error/log entries; inspect session diagnostics for details.");
        }

        return warnings.isEmpty() ? null : String.join(System.lineSeparator(), warnings);
    }
}

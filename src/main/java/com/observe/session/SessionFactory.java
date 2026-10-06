package com.observe.session;

import com.chrisnewland.jitwatch.parser.ILogParser;
import com.observe.analysis.model.ParserInfo;
import com.observe.analysis.parser.LogFormat;
import com.observe.analysis.parser.ParseCollector;
import com.observe.analysis.parser.ParserFactory;
import com.observe.analysis.report.JitReportBuilder;
import com.observe.analysis.report.ReportRunner;
import com.observe.analysis.report.ReportRunnerFactory;
import com.observe.app.cli.Options;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;

public final class SessionFactory {

    private SessionFactory() {
    }

    public static SessionReport parse(String id, String name, Path logFile) throws SessionParseException {
        return parse(id, name, logFile, new Options());
    }

    public static SessionReport parse(String id, String name, Path logFile, Options options) throws SessionParseException {
        if (id == null || id.isBlank()) {
            throw new SessionParseException("session id is null or blank");
        }

        if (logFile == null) {
            throw new SessionParseException("logFile is null");
        }

        if (!Files.isReadable(logFile)) {
            throw new SessionParseException("Log file is not readable: " + logFile);
        }

        Options effective = options == null ? new Options() : options;
        LogFormat format = effective.format == null ? LogFormat.HOTSPOT : effective.format;

        ParseCollector collected = new ParseCollector();
        ILogParser parser = ParserFactory.create(format, collected);

        try {
            parser.processLogFile(logFile.toFile(), collected.errorListener());
        } catch (Exception e) {
            throw new SessionParseException("Failed to parse " + logFile, e);
        }

        ReportRunner report = new ReportRunnerFactory(new JitReportBuilder(parser), logFile.toFile(), effective, collected).build();

        ParserInfo info = report.getParserInfo();
        String warning = computeWarning(info);
        Session.Status status = info.hasParseError ? Session.Status.ERROR : (warning == null ? Session.Status.OK : Session.Status.WARN);

        return SessionReport.builder()
            .id(id)
            .name(name)
            .loadedAt(Instant.now())
            .state(Session.State.DONE)
            .status(status)
            .warning(warning)
            .report(report)
            .build();
    }

    private static String computeWarning(ParserInfo info) {
        if (info.hasParseError) return null;
        if (!info.assemblyAvailable) return "hsdis not available";
        if (info.classLocations.isEmpty()) return "classpath empty — bytecode unavailable";

        return null;
    }
}
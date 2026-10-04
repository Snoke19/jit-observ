package com.observe.workspace.session;

import com.chrisnewland.jitwatch.parser.ILogParser;
import com.observe.command.Options;
import com.observe.model.ParserInfo;
import com.observe.parser.LogFormat;
import com.observe.parser.ParseCollector;
import com.observe.parser.ParserFactory;
import com.observe.report.JitReportBuilder;
import com.observe.report.ReportRunner;

import java.nio.file.Files;
import java.nio.file.Path;

public final class SessionFactory {

    private SessionFactory() {
        // static factory
    }

    public static Session parse(String id, String name, Path logFile)
        throws SessionParseException {
        return parse(id, name, logFile, new Options());
    }

    public static Session parse(String id, String name, Path logFile, Options options) throws SessionParseException {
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

        ReportRunner report = new ReportRunner(new JitReportBuilder(parser), logFile.toFile(), effective, collected);

        ParserInfo info = report.getParserInfo();
        String warning = computeWarning(info);
        Session.Status status = info.hasParseError ? Session.Status.ERROR : (warning == null ? Session.Status.OK : Session.Status.WARN);

        return Session.done(id, name, logFile, report, status, warning);
    }

    private static String computeWarning(ParserInfo info) {
        if (info.hasParseError) return null;
        if (!info.assemblyAvailable) return "hsdis not available";
        if (info.classLocations.isEmpty()) return "classpath empty — bytecode unavailable";

        return null;
    }
}
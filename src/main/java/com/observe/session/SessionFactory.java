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

/**
 * Entry point for parsing a JIT log file into a {@link ParsedSession}.
 */
@Slf4j
public final class SessionFactory {

    private SessionFactory() {
    }

    public static ParsedSession parse(String id, String name, Path logFile) throws SessionParseException {
        if (id == null || id.isBlank()) {
            throw new SessionParseException("session id is null or blank");
        }

        if (logFile == null) {
            throw new SessionParseException("logFile is null");
        }

        if (!Files.isReadable(logFile)) {
            throw new SessionParseException("Log file is not readable: " + logFile);
        }

        LogFormat format = LogFormat.HOTSPOT;

        ParseCollector collected = new ParseCollector();
        ILogParser parser = ParserFactory.create(format, collected);

        try {
            parser.processLogFile(logFile.toFile(), collected);
        } catch (Exception e) {
            throw new SessionParseException("Failed to parse " + logFile, e);
        }

        ReportRunner report = new ReportRunnerFactory(new JitReportBuilder(parser), logFile.toFile(), collected).build();

        ParserInfo info = report.parserInfo();
        String warning = computeWarning(info);
        Session.Status status = info.isHasParseError()
            ? Session.Status.ERROR
            : (warning == null ? Session.Status.OK : Session.Status.WARN);

        log.info(
            "Session parsed: id={}, name={}, status={}, warning={}, jdk={}, lines=[header={}, classLoader={}, compilation={}, assembly={}], classes=[located={}, locations={}]",
            id,
            name,
            status,
            warning,
            info.getJdkMajorVersion(),
            info.getHeaderLines(),
            info.getClassLoaderLines(),
            info.getCompilationLines(),
            info.getAssemblyLines(),
            info.getLocatedClasses().size(),
            info.getClassLocations().size()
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

    private static String computeWarning(ParserInfo info) {
        String logFile = info.getLogFile();

        if (info.isHasParseError()) {
            log.warn(
                "Skipping session warning check because log has parse errors: logFile={}, parseErrors={}, logMessages={}",
                logFile,
                info.getParseErrors().size(),
                info.getLogMessages().size()
            );
            return null;
        }

        if (!info.isAssemblyAvailable()) {
            log.warn(
                "Session warning [hsdis not available]: logFile={}, expectedBinary={}, searchEnv={}, assemblyLinesInLog={}",
                logFile,
                info.getDisassemblerFilename(),
                info.getDisassemblerLibraryPath(),
                info.getAssemblyLines()
            );
            return "hsdis not available";
        }

        if (info.getClassLocations().isEmpty()) {
            log.warn(
                "Session warning [classpath empty — bytecode unavailable]: logFile={}, classLoaderLines={}, locatedClasses={}",
                logFile,
                info.getClassLoaderLines(),
                info.getLocatedClasses().size()
            );
            return "classpath empty — bytecode unavailable";
        }

        if (info.isHiddenClassWarningNeeded()) {
            log.warn(
                "Session warning [hidden/dynamic classes not located]: logFile={}, jdk={}",
                logFile,
                info.getJdkMajorVersion()
            );
            return info.getHiddenClassWarning();
        }

        log.debug(
            "No session warnings: logFile={}, disassembler={}, classLocations={}, locatedClasses={}",
            logFile,
            info.getDisassemblerFilename(),
            info.getClassLocations().size(),
            info.getLocatedClasses().size()
        );
        return null;
    }
}

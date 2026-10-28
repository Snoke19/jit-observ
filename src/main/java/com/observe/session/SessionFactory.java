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

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.*;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * Entry point for parsing a JIT log file into a {@link ParsedSession}.
 */
@Slf4j
public final class SessionFactory {

    private static final String CLASS_LOCATIONS_ENV = "JITWATCH_CLASS_LOCATIONS";
    private static final String HEADER_CLASSPATH = "java.class.path=";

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
        configureClassLocations(parser, logFile);

        try {
            parser.processLogFile(logFile.toFile(), collected);
        } catch (Exception e) {
            throw new SessionParseException("Failed to parse " + logFile, e);
        }

        ReportRunner report = new ReportRunnerFactory(new JitReportBuilder(parser), name, collected).build();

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

    private static void configureClassLocations(ILogParser parser, Path logFile) {
        String explicitLocations = System.getenv(CLASS_LOCATIONS_ENV);

        if (explicitLocations != null && !explicitLocations.isBlank()) {
            parser.getConfig().setClassLocations(
                Arrays.stream(explicitLocations.split(Pattern.quote(File.pathSeparator)))
                    .map(String::trim)
                    .filter(path -> !path.isEmpty())
                    .toList()
            );
        } else {
            applyLogClasspath(parser, logFile);
        }

        Path root = artifactsRoot(logFile);

        Set<String> locations = new LinkedHashSet<>(parser.getConfig().getConfiguredClassLocations());

        for (String dir : List.of("DUMP_LAMBDA_PROXY_CLASS_FILES", "DUMP_CLASS_FILES")) {
            Path path = root.resolve(dir).normalize();

            if (Files.isDirectory(path)) {
                locations.add(path.toString());
            } else {
                log.debug("Dump directory not found: {}", path);
            }
        }

        parser.getConfig().setClassLocations(new ArrayList<>(locations));
    }

    private static Path artifactsRoot(Path logFile) {
        String configured = System.getenv("JITWATCH_ARTIFACTS_DIR");

        return configured != null && !configured.isBlank()
            ? Path.of(configured).toAbsolutePath().normalize()
            : logFile.toAbsolutePath().normalize().getParent();
    }

    /**
     * Use an explicit class-location override when supplied. Otherwise, fall back
     * to the classpath recorded in the log. Those paths belong to the JVM that
     * produced the log and may not exist in this process or container.
     */
    private static void applyLogClasspath(ILogParser parser, Path logFile) {
        try (Stream<String> lines = Files.lines(logFile)) {
            lines.limit(200)
                .map(String::trim)
                .filter(line -> line.startsWith(HEADER_CLASSPATH))
                .findFirst()
                .ifPresent(line -> parser.getConfig().setClassLocations(classLocations(line)));
        } catch (Exception e) {
            log.debug("Could not read classpath from log header: logFile={}", logFile, e);
        }
    }

    static List<String> classLocations(String classpathLine) {
        String raw = classpathLine.substring(HEADER_CLASSPATH.length()).trim();

        String separator;
        if (raw.contains(";") || isWindowsDrivePath(raw)) {
            separator = ";";
        } else if (raw.contains(":")) {
            separator = ":";
        } else {
            separator = File.pathSeparator;
        }

        return Arrays.stream(raw.split(Pattern.quote(separator))).map(String::trim)
            .filter(entry -> !entry.isEmpty())
            .toList();
    }

    private static boolean isWindowsDrivePath(String value) {
        return value.length() >= 3 &&
            Character.isLetter(value.charAt(0)) &&
            value.charAt(1) == ':' &&
            (value.charAt(2) == '\\' || value.charAt(2) == '/');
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

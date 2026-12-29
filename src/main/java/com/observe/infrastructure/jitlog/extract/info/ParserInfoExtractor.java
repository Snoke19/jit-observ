package com.observe.infrastructure.jitlog.extract.info;

import com.chrisnewland.jitwatch.model.IReadOnlyJITDataModel;
import com.chrisnewland.jitwatch.model.SplitLog;
import com.chrisnewland.jitwatch.parser.ILogParser;
import com.observe.infrastructure.jitlog.extract.JvmLogHeaderReader;
import com.observe.infrastructure.jitlog.extract.info.records.*;
import com.observe.infrastructure.jitlog.extract.info.sanitizer.ClasspathLocationSanitizer;

import javax.xml.stream.XMLStreamException;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

import static com.observe.infrastructure.jitlog.extract.info.sanitizer.ClasspathLocationRule.standardRules;

public class ParserInfoExtractor {

    private static final ClasspathLocationSanitizer DIAGNOSTIC_SANITIZER = new ClasspathLocationSanitizer(standardRules());

    private static final String ARCHIVE_PREFIX = "Could not read bytecode archive ";
    private static final List<String> PATH_PREFIXES = List.of(
        "Adding configured classpath: ",
        "Adding parsed classpath: ",
        ARCHIVE_PREFIX
    );
    private static final String PARSER_NAME = "JITWatch";
    private static final String PARSER_VERSION = "1.7.0";

    private final ParserInfoContext context;
    private final ILogParser logParser;
    private final SessionMetadata session;
    private final IReadOnlyJITDataModel model;
    private final boolean parseCompleted;
    private final ILogParser parser;
    private final Path logFile;
    private final ClasspathInfo classpath;
    private final ParseDiagnostics diagnostics;

    public ParserInfoExtractor(ParserInfoContext context) {
        this.context = Objects.requireNonNull(context, "context");
        this.logParser = context.parser();
        this.session = context.session();
        this.model = context.parser().getModel();
        this.parseCompleted = context.parseCompleted();
        this.parser = context.parser();
        this.logFile = context.logFile();
        this.classpath = context.classpath();
        this.diagnostics = context.diagnostics();
    }

    public ParserInfo extract() {
        ParserInfo info = new ParserInfo();
        info.setLogFile(session.logDisplayName());
        info.setMainClass(logParser.getVMCommand());
        info.setBaseTimestamp(model.getBaseTimestamp());
        info.setParseCompleted(parseCompleted);
        info.setParserName(PARSER_NAME);
        info.setParserVersion(PARSER_VERSION);
        info.setLogFormat(session.format().displayName());

        SplitLog splitLog = parser.getSplitLog();
        if (splitLog != null) {
            info.setHeaderLines(splitLog.getHeaderLines().size());
            info.setClassLoaderLines(splitLog.getClassLoaderLines().size());
            info.setCompilationLines(splitLog.getCompilationLines().size());
            info.setAssemblyLines(splitLog.getAssemblyLines().size());
        }

        Optional<JvmLogHeaderReader.JvmLogHeader> jvmLogHeaderOptional = readJvmLogHeader(info);
        if (jvmLogHeaderOptional.isPresent()) {
            JvmLogHeaderReader.JvmLogHeader jvmLogHeader = jvmLogHeaderOptional.get();

            formatVmVersion(jvmLogHeader.vmVersion()).ifPresent(info::setVmVersion);
            trimmedNonBlank(jvmLogHeader.vmVersion().info()).ifPresent(info::setVmVersionInfo);
        }

        info.setModelClassesCount(ModelClassCounter.count(context.parser().getModel().getPackageManager()));
        info.setLoggedClassLocationsCount(context.classpath().classLocations().size());

        addDiagnostics(info.getWarnings(), classpath.warnings());
        addDiagnostics(info.getParseErrors(), diagnostics.parseErrors());
        addDiagnostics(info.getWarnings(), diagnostics.warnings());
        addDiagnostics(info.getParserMessages(), diagnostics.messages());

        if (parser.isHiddenClassWarningNeeded()) {
            String message = parser.getHiddenClassWarningMessage();
            if (message != null && !message.isBlank()) {
                info.getWarnings().add(message);
            }
        }

        return info;
    }

    private static Optional<String> formatVmVersion(JvmLogHeaderReader.VmVersion vmVersion) {
        Optional<String> name = trimmedNonBlank(vmVersion.name());
        Optional<String> release = trimmedNonBlank(vmVersion.release());

        return name
            .map(n -> release.map(r -> n + " (" + r + ")").orElse(n))
            .or(() -> release);
    }

    private static Optional<String> trimmedNonBlank(String value) {
        return Optional.ofNullable(value)
            .map(String::strip)
            .filter(s -> !s.isEmpty());
    }

    private static void addDiagnostics(List<String> destination, List<String> entries) {
        for (String entry : entries) {
            if (entry == null) continue;

            destination.add(sanitizeDiagnostic(entry));
        }
    }

    private static String sanitizeDiagnostic(String entry) {
        for (String prefix : PATH_PREFIXES) {
            if (!entry.startsWith(prefix)) continue;

            if (prefix.equals(ARCHIVE_PREFIX)) {
                return sanitizeArchive(entry, prefix);
            }

            return prefix + DIAGNOSTIC_SANITIZER.sanitize(entry.substring(prefix.length()));
        }
        return entry;
    }

    private static String sanitizeArchive(String entry, String prefix) {
        int separator = entry.indexOf(": ", prefix.length());
        if (separator < 0) return entry;

        String archive = entry.substring(prefix.length(), separator);
        String sanitized = DIAGNOSTIC_SANITIZER.sanitize(archive);
        return prefix + sanitized + entry.substring(separator).replace(archive, sanitized);
    }

    private Optional<JvmLogHeaderReader.JvmLogHeader> readJvmLogHeader(ParserInfo info) {
        try {
            return JvmLogHeaderReader.readHeader(logFile);
        } catch (IOException | XMLStreamException e) {
            info.getWarnings().add("Could not read JVM log header (" + session.logDisplayName() + "): " + e.getMessage());
        }

        return Optional.empty();
    }
}

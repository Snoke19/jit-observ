package com.observe.infrastructure.jitlog.extract.info;

import com.chrisnewland.jitwatch.model.SplitLog;
import com.observe.infrastructure.jitlog.extract.info.records.ParserInfo;
import com.observe.infrastructure.jitlog.extract.info.records.ParserInfoContext;
import com.observe.infrastructure.jitlog.extract.info.records.SessionMetadata;
import com.observe.infrastructure.jitlog.extract.info.sanitizer.ClasspathLocationSanitizer;
import com.observe.infrastructure.jitlog.extract.props.JvmLogHeaderReader;

import javax.xml.stream.XMLStreamException;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

import static com.observe.infrastructure.jitlog.extract.info.sanitizer.ClasspathLocationRule.standardRules;

public final class ParserInfoExtractor {

    private static final ClasspathLocationSanitizer DIAGNOSTIC_SANITIZER = new ClasspathLocationSanitizer(standardRules());

    private static final String ARCHIVE_PREFIX = "Could not read bytecode archive ";
    private static final List<String> PATH_PREFIXES = List.of(
        "Adding configured classpath: ",
        "Adding parsed classpath: ",
        ARCHIVE_PREFIX
    );
    private static final String PARSER_NAME = "JITWatch";
    private static final String PARSER_VERSION = "1.7.0";

    public static ParserInfo extract(ParserInfoContext context) {
        ParserInfo info = new ParserInfo();
        info.setLogFile(context.session().logDisplayName());
        info.setMainClass(context.parser().getVMCommand());
        info.setBaseTimestamp(context.parser().getModel().getBaseTimestamp());
        info.setParseCompleted(context.parseCompleted());
        info.setParserName(PARSER_NAME);
        info.setParserVersion(PARSER_VERSION);
        info.setLogFormat(context.session().format().displayName());

        SplitLog splitLog = context.parser().getSplitLog();
        if (splitLog != null) {
            info.setHeaderLines(splitLog.getHeaderLines().size());
            info.setClassLoaderLines(splitLog.getClassLoaderLines().size());
            info.setCompilationLines(splitLog.getCompilationLines().size());
            info.setAssemblyLines(splitLog.getAssemblyLines().size());
        }

        Optional<JvmLogHeaderReader.JvmLogHeader> jvmLogHeaderOptional = readJvmLogHeader(info, context.logFile(), context.session());
        if (jvmLogHeaderOptional.isPresent()) {
            JvmLogHeaderReader.JvmLogHeader jvmLogHeader = jvmLogHeaderOptional.get();

            formatVmVersion(jvmLogHeader.vmVersion()).ifPresent(info::setVmVersion);
            trimmedNonBlank(jvmLogHeader.vmVersion().info()).ifPresent(info::setVmVersionInfo);
        }

        info.setModelClassesCount(ModelClassCounter.count(context.parser().getModel().getPackageManager()));
        info.setLoggedClassLocationsCount(context.classpath().classLocations().size());

        addDiagnostics(info.getWarnings(), context.classpath().warnings());
        addDiagnostics(info.getParseErrors(), context.diagnostics().parseErrors());
        addDiagnostics(info.getWarnings(), context.diagnostics().warnings());
        addDiagnostics(info.getParserMessages(), context.diagnostics().messages());

        if (context.parser().isHiddenClassWarningNeeded()) {
            String message = context.parser().getHiddenClassWarningMessage();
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

    private static Optional<JvmLogHeaderReader.JvmLogHeader> readJvmLogHeader(ParserInfo info, Path logFile, SessionMetadata session) {
        try {
            return JvmLogHeaderReader.readHeader(logFile);
        } catch (IOException | XMLStreamException e) {
            info.getWarnings().add("Could not read JVM log header (" + session.logDisplayName() + "): " + e.getMessage());
        }

        return Optional.empty();
    }
}

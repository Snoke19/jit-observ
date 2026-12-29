package com.observe.infrastructure.jitlog.extract.info;

import com.chrisnewland.jitwatch.parser.ILogParser;
import com.observe.domain.jitlog.extract.info.ParserInfo;
import com.observe.infrastructure.jitlog.extract.info.records.ClasspathInfo;
import com.observe.infrastructure.jitlog.extract.info.records.ParseDiagnostics;
import com.observe.infrastructure.jitlog.extract.info.sanitizer.ClasspathLocationSanitizer;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;

import java.util.List;

import static com.observe.infrastructure.jitlog.extract.info.sanitizer.ClasspathLocationRule.standardRules;

@RequiredArgsConstructor
final class DiagnosticsExtractor {

    private static final ClasspathLocationSanitizer DIAGNOSTIC_SANITIZER = new ClasspathLocationSanitizer(standardRules());

    private static final String ARCHIVE_PREFIX = "Could not read bytecode archive ";
    private static final List<String> PATH_PREFIXES = List.of(
        "Adding configured classpath: ",
        "Adding parsed classpath: ",
        ARCHIVE_PREFIX
    );

    @NonNull
    private final ClasspathInfo classpath;

    @NonNull
    private final ParseDiagnostics diagnostics;

    @NonNull
    private final ILogParser parser;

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

    void extract(ParserInfo info) {
        addDiagnostics(info.getWarnings(), classpath.warnings());
        addDiagnostics(info.getParseErrors(), diagnostics.parseErrors());
        addDiagnostics(info.getWarnings(), diagnostics.warnings());
        addDiagnostics(info.getParserMessages(), diagnostics.messages());

        if (parser.isHiddenClassWarningNeeded()) {
            String message = parser.getHiddenClassWarningMessage();
            if (message != null && !message.isBlank() && !info.getWarnings().contains(message)) {
                info.getWarnings().add(message);
            }
        }
    }

    private static String sanitizeArchive(String entry, String prefix) {
        int separator = entry.indexOf(": ", prefix.length());
        if (separator < 0) return entry;

        String archive = entry.substring(prefix.length(), separator);
        String sanitized = DIAGNOSTIC_SANITIZER.sanitize(archive);
        return prefix + sanitized + entry.substring(separator).replace(archive, sanitized);
    }
}

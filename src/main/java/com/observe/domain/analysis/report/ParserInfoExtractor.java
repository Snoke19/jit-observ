package com.observe.domain.analysis.report;

import com.chrisnewland.jitwatch.model.*;
import com.chrisnewland.jitwatch.parser.ILogParser;
import com.observe.domain.analysis.model.ParserInfo;
import com.observe.domain.analysis.parser.LogFormat;
import com.observe.domain.analysis.parser.ParseCollector;
import com.observe.domain.analysis.parser.configuration.SessionParserConfigurer;
import lombok.Getter;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

/**
 * Builds the ParserInfo piece of the report: everything about the parse itself
 * (main class, JVM version, classpath, split-log line counts, warnings) plus
 * model-level scalars (JDK version, base timestamp, end-of-log tag, registered
 * classes).
 *
 * <p>The raw log header is deliberately not copied into the report: its
 * {@code <args>} and {@code <properties>} content carries the producer's JVM
 * arguments, system properties and filesystem paths. Only the safe facts this
 * page needs are extracted from it here ({@code <vm_version><release>} and the
 * {@code java.class.path} fallback).</p>
 *
 * <p>The model is encapsulated, so this builder writes through the ParserInfo
 * setters and mutates the final list fields through their getters.</p>
 *
 * <p>Further pieces (stats, compilations, code cache, tag census, ...) will be
 * added here later.</p>
 */
@Getter
public class ParserInfoExtractor {

    public static final String PARSER_NAME = "JITWatch";
    public static final String PARSER_VERSION = "1.7.0";

    private final IReadOnlyJITDataModel model;
    private final ILogParser parser;
    private final LogFormat logFormat;

    /**
     * @param logFormat the format actually selected for this parse (from the
     *                  request configuration); recorded on
     *                  {@code ParserInfo.logFormat} so the report reflects
     *                  what parsed the log, not a hardcoded assumption
     */
    public ParserInfoExtractor(ILogParser parser, LogFormat logFormat) {
        this.parser = Objects.requireNonNull(parser, "parser");
        this.model = parser.getModel();
        this.logFormat = Objects.requireNonNull(logFormat, "logFormat");
    }

    /**
     * @param logFilePath         display name of the parsed log, recorded on the piece
     *                            (never a server-local path; may be null when unknown)
     * @param configuredLocations server-side class/source locations the parser was
     *                            configured with for this parse (may be null when unknown)
     * @param collected           diagnostics collected from the parse-time listeners
     *                            (may be null when unknown)
     */
    public ParserInfo buildParserInfo(String logFilePath,
                                      SessionParserConfigurer.ResolvedLocations configuredLocations,
                                      ParseCollector collected) {
        ParserInfo info = new ParserInfo();
        info.setLogFile(logFilePath);
        info.setMainClass(parser.getVMCommand());
        info.setHasParseError(parser.hasParseError());
        info.setJdkMajorVersion(model.getJDKMajorVersion());
        info.setBaseTimestamp(model.getBaseTimestamp());
        info.setParseCompleted(model.getEndOfLogTag() != null);
        info.setParserName(PARSER_NAME);
        info.setParserVersion(PARSER_VERSION);
        info.setLogFormat(logFormat.displayName());
        try {
            info.setHiddenClassWarningNeeded(parser.isHiddenClassWarningNeeded());
            info.setHiddenClassWarning(parser.getHiddenClassWarningMessage());
        } catch (LinkageError ignored) {
            // Optional information. These are default interface methods, so against
            // an older JITWatch jar the call fails with NoSuchMethodError.
        }

        ParsedClasspath classpath = parser.getParsedClasspath();
        if (classpath != null && classpath.getClassLocations() != null) {
            info.getLoggedClassLocations().addAll(classpath.getClassLocations());
        }

        SplitLog splitLog = parser.getSplitLog();
        if (splitLog != null) {
            info.setHeaderLines(size(splitLog.getHeaderLines()));
            info.setClassLoaderLines(size(splitLog.getClassLoaderLines()));
            info.setCompilationLines(size(splitLog.getCompilationLines()));
            info.setAssemblyLines(size(splitLog.getAssemblyLines()));
            if (info.getLoggedClassLocations().isEmpty()) {
                extractHeaderClasspath(info.getLoggedClassLocations(), splitLog.getHeaderLines());
            }
            if (info.getVmVersion() == null) {
                info.setVmVersion(extractVmVersion(headerLinesAsStrings(splitLog.getHeaderLines())));
            }
        }

        collectModelClasses(info.getModelClasses(), model.getPackageManager());

        if (configuredLocations != null) {
            info.getConfiguredClassLocations().addAll(configuredLocations.classLocations());
            info.getConfiguredSourceLocations().addAll(configuredLocations.sourceLocations());
            info.getConfigurationWarnings().addAll(configuredLocations.warnings());
        }
        if (collected != null) {
            info.getParseErrors().addAll(collected.parseErrors());
            info.getParserWarnings().addAll(collected.warnings());
            info.getParserMessages().addAll(collected.messages());
        }
        return info;
    }

    /**
     * Walks {@code PackageManager.getRootPackages()} recursively and collects the
     * fully-qualified name of every {@code MetaClass} that JITWatch registered in
     * the model during parsing, sorted alphabetically.
     */
    private void collectModelClasses(List<String> target, PackageManager packageManager) {
        if (packageManager == null || packageManager.getRootPackages() == null) return;

        for (MetaPackage root : packageManager.getRootPackages()) {
            collectFromPackage(target, root);
        }

        Collections.sort(target);
    }

    private void collectFromPackage(List<String> target, MetaPackage metaPackage) {
        if (metaPackage == null) return;

        List<MetaClass> classes = metaPackage.getPackageClasses();

        if (classes != null) {
            for (MetaClass mc : classes) {
                if (mc != null && mc.getFullyQualifiedName() != null) {
                    target.add(mc.getFullyQualifiedName());
                }
            }
        }

        List<MetaPackage> children = metaPackage.getChildPackages();
        if (children != null) {
            for (MetaPackage child : children) {
                collectFromPackage(target, child);
            }
        }
    }

    /**
     * Fallback for JDK 9+ / {@code -XX:LogFile=...} logs where no {@code [Loaded ...]}
     * lines are present in the file: extracts entries from {@code java.class.path=}
     * inside the {@code <properties>} header block.
     */
    private void extractHeaderClasspath(List<String> target, List<NumberedLine> headerLines) {
        if (headerLines == null) return;

        final String prefix = "java.class.path=";

        for (NumberedLine nl : headerLines) {
            String line = nl.getLine();
            if (line == null) continue;
            String trimmed = line.trim();

            if (trimmed.startsWith(prefix)) {
                String raw = trimmed.substring(prefix.length()).trim();

                for (String part : splitClasspathEntries(raw)) {
                    String entry = part.trim();

                    if (!entry.isEmpty() && !".".equals(entry) && !target.contains(entry)) {
                        target.add(entry);
                    }
                }
            }
        }
    }

    /**
     * Extracts the {@code <release>} value from the {@code <vm_version>} block of
     * the raw header lines. Handles both the multi-line form the JVM writes
     * ({@code <release>} on its own line, value on the next, {@code </release>}
     * on the last) and a single-line {@code <release>value</release>}.
     * Lines outside the {@code <vm_version>} block are never considered.
     *
     * @return the release text, or null when the header has no
     * {@code <vm_version><release>} block or it carries no value
     */
    public static String extractVmVersion(List<String> headerLines) {
        if (headerLines == null) return null;

        final String openTag = "<release>";
        final String closeTag = "</release>";

        boolean inVmVersion = false;
        boolean inRelease = false;
        StringBuilder release = new StringBuilder();

        for (String line : headerLines) {
            if (line == null) continue;
            String trimmed = line.trim();

            if (inRelease) {
                if (trimmed.equals(closeTag)) {
                    return release.isEmpty() ? null : release.toString();
                }
                if (!trimmed.isEmpty()) {
                    if (!release.isEmpty()) release.append(' ');
                    release.append(trimmed);
                }
            } else if (inVmVersion) {
                if (trimmed.startsWith("</vm_version")) {
                    inVmVersion = false;
                } else if (trimmed.equals(openTag)) {
                    inRelease = true;
                    release = new StringBuilder();
                } else if (trimmed.startsWith(openTag) && trimmed.endsWith(closeTag)
                    && trimmed.length() > openTag.length() + closeTag.length()) {
                    return trimmed.substring(openTag.length(), trimmed.length() - closeTag.length()).trim();
                }
            } else if (trimmed.startsWith("<vm_version")) {
                inVmVersion = true;
            }
        }
        return null;
    }

    private static List<String> headerLinesAsStrings(List<NumberedLine> lines) {
        List<String> result = new ArrayList<>();
        if (lines == null) return result;
        for (NumberedLine nl : lines) {
            result.add(nl.getLine());
        }
        return result;
    }

    /**
     * Splits a {@code java.class.path} value without relying on the separator of
     * the machine doing the parsing: logs are often produced on another OS.
     * A semicolon means a Windows list; otherwise colons separate entries, except
     * for a Windows drive-letter prefix such as {@code C:\app\application.jar}.
     */
    public static List<String> splitClasspathEntries(String raw) {
        List<String> entries = new ArrayList<>();
        if (raw == null || raw.isBlank()) {
            return entries;
        }

        char separator = raw.indexOf(';') >= 0 ? ';' : ':';
        int start = 0;

        for (int i = 0; i < raw.length(); i++) {
            if (raw.charAt(i) == separator && !isWindowsDriveColon(raw, i)) {
                entries.add(raw.substring(start, i));
                start = i + 1;
            }
        }
        entries.add(raw.substring(start));
        return entries;
    }

    private static boolean isWindowsDriveColon(String value, int index) {
        if (value.charAt(index) != ':' || index + 1 >= value.length()) {
            return false;
        }
        char next = value.charAt(index + 1);
        if (next != '\\' && next != '/') {
            return false;
        }
        if (index == 1) {
            return Character.isLetter(value.charAt(0));
        }
        return index >= 2
            && Character.isLetter(value.charAt(index - 1))
            && (value.charAt(index - 2) == ';' || value.charAt(index - 2) == ':');
    }

    private int size(List<?> list) {
        return list == null ? 0 : list.size();
    }
}

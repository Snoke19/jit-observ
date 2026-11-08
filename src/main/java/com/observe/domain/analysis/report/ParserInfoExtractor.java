package com.observe.domain.analysis.report;

import com.chrisnewland.jitwatch.model.*;
import com.chrisnewland.jitwatch.parser.ILogParser;
import com.observe.domain.analysis.model.ParserInfo;
import com.observe.domain.analysis.parser.ParserEnvironment;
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

    private final IReadOnlyJITDataModel model;
    private final ILogParser parser;

    public ParserInfoExtractor(ILogParser parser) {
        this.parser = Objects.requireNonNull(parser, "parser");
        this.model = parser.getModel();
    }

    /**
     * @param logFilePath display name of the parsed log, recorded on the piece
     *                    (never a server-local path; may be null when unknown)
     * @param parseErrors errors reported by the ILogParseErrorListener during parsing
     *                    (may be null)
     * @param logMessages entries reported by the parser's ILogListener during parsing
     *                    (may be null)
     */
    public ParserInfo buildParserInfo(String logFilePath, List<String> parseErrors, List<String> logMessages) {
        ParserInfo info = new ParserInfo();
        info.setLogFile(logFilePath);
        // ILogParser.getVMCommand() returns the <vm_arguments><command> text: the
        // main class / launcher target, not the full command line. The <args>
        // element is never read.
        info.setMainClass(parser.getVMCommand());
        info.setHasParseError(parser.hasParseError());
        info.setJdkMajorVersion(model.getJDKMajorVersion());
        info.setBaseTimestamp(model.getBaseTimestamp());
        info.setParseCompleted(model.getEndOfLogTag() != null);
        info.setParserName(ParserEnvironment.PARSER_NAME);
        info.setParserVersion(ParserEnvironment.PARSER_VERSION);
        info.setLogFormat(ParserEnvironment.LOG_FORMAT);
        try {
            info.setHiddenClassWarningNeeded(parser.isHiddenClassWarningNeeded());
            info.setHiddenClassWarning(parser.getHiddenClassWarningMessage());
        } catch (LinkageError ignored) {
            // Optional information. These are default interface methods, so against
            // an older JITWatch jar the call fails with NoSuchMethodError.
        }

        ParsedClasspath classpath = parser.getParsedClasspath();
        if (classpath != null && classpath.getClassLocations() != null) {
            info.getClassLocations().addAll(classpath.getClassLocations());
        }

        SplitLog splitLog = parser.getSplitLog();
        if (splitLog != null) {
            info.setHeaderLines(size(splitLog.getHeaderLines()));
            info.setClassLoaderLines(size(splitLog.getClassLoaderLines()));
            info.setCompilationLines(size(splitLog.getCompilationLines()));
            info.setAssemblyLines(size(splitLog.getAssemblyLines()));
            if (info.getClassLocations().isEmpty()) {
                extractHeaderClasspath(info.getClassLocations(), splitLog.getHeaderLines());
            }
            if (info.getVmVersion() == null) {
                info.setVmVersion(extractVmVersion(headerLinesAsStrings(splitLog.getHeaderLines())));
            }
        }

        // Populate modelClasses by walking PackageManager's root packages: every
        // class JITWatch created a MetaClass for while parsing is registered in
        // its MetaPackage under model.getPackageManager(). Registration does not
        // imply that bytecode was found (see MetaClass.isMissingDef).
        collectModelClasses(info.getModelClasses(), model.getPackageManager());

        // parseErrors / logMessages are collected by the listeners during parsing,
        // before this builder runs, so they are handed in from the outside.
        if (parseErrors != null) {
            info.getParseErrors().addAll(parseErrors);
        }
        if (logMessages != null) {
            info.getLogMessages().addAll(logMessages);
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

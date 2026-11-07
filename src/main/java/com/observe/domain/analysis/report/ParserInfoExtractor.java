package com.observe.domain.analysis.report;

import com.chrisnewland.jitwatch.model.*;
import com.chrisnewland.jitwatch.parser.ILogParser;
import com.observe.domain.analysis.model.HeaderLine;
import com.observe.domain.analysis.model.ParserInfo;
import lombok.Getter;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

/**
 * Builds the ParserInfo piece of the report: everything about the parse itself
 * (VM command, classpath, split-log line counts, header lines, disassembler
 * availability, warnings) plus model-level scalars (JDK version, base timestamp).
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
        info.setVmCommand(parser.getVMCommand());
        info.setHasParseError(parser.hasParseError());
        info.setJdkMajorVersion(model.getJDKMajorVersion());
        info.setBaseTimestamp(model.getBaseTimestamp());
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
            copyNumbered(info.getHeader(), splitLog.getHeaderLines());
            if (info.getClassLocations().isEmpty()) {
                extractHeaderClasspath(info.getClassLocations(), splitLog.getHeaderLines());
            }
        }

        // Populate locatedClasses by walking PackageManager's root packages:
        // every class JITWatch resolved and loaded via buildAndGetMetaClass(...)
        // is registered in its MetaPackage under model.getPackageManager().
        collectLocatedClasses(info.getLocatedClasses(), model.getPackageManager());

        // modelParseErrors stays empty: IReadOnlyJITDataModel in 1.7.0 exposes no
        // error list (parser errors go through ILogParseErrorListener -> parseErrors
        // and ILogListener.handleErrorEntry -> logMessages).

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

    private void copyNumbered(List<HeaderLine> target, List<NumberedLine> lines) {
        if (lines == null) return;
        for (NumberedLine nl : lines) {
            target.add(new HeaderLine(nl.getLineNumber(), nl.getLine()));
        }
    }

    /**
     * Walks {@code PackageManager.getRootPackages()} recursively and collects the
     * fully-qualified name of every {@code MetaClass} that JITWatch resolved and
     * loaded into the model during parsing, sorted alphabetically.
     */
    private void collectLocatedClasses(List<String> target, PackageManager packageManager) {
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

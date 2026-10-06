package com.observe.analysis.report;

import com.chrisnewland.jitwatch.model.*;
import com.chrisnewland.jitwatch.parser.ILogParser;
import com.chrisnewland.jitwatch.util.DisassemblyUtil;
import com.observe.analysis.model.HeaderLine;
import com.observe.analysis.model.ParserInfo;
import lombok.Getter;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.regex.Pattern;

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
public class JitReportBuilder {

    private final IReadOnlyJITDataModel model;
    private final ILogParser parser;

    public JitReportBuilder(ILogParser parser) {
        this.parser = Objects.requireNonNull(parser, "parser");
        this.model = parser.getModel();
    }

    public ParserInfo buildParserInfo(String logFilePath) {
        return buildParserInfo(logFilePath, null, null);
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
        } catch (Throwable ignored) {
            // Optional information. Throwable (not Exception) on purpose: these are
            // default interface methods, so against an older JITWatch jar the call
            // fails with NoSuchMethodError, which is an Error.
        }
        try {
            info.setDisassemblerFilename(DisassemblyUtil.getDisassemblerFilename());
            info.setDisassemblerLibraryPath(DisassemblyUtil.getDynamicLibraryPath());
            info.setAssemblyAvailable(isDisassemblerAvailableSafe(info.getDisassemblerFilename()));
        } catch (Throwable ignored) {
            // Optional information. Throwable on purpose: without hsdis the
            // disassembler lookup can fail with UnsatisfiedLinkError, an Error.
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
                String sep = raw.contains(";") ? ";" : File.pathSeparator;

                for (String part : raw.split(Pattern.quote(sep))) {
                    String entry = part.trim();

                    if (!entry.isEmpty() && !".".equals(entry) && !target.contains(entry)) {
                        target.add(entry);
                    }
                }
            }
        }
    }

    private int size(List<?> list) {
        return list == null ? 0 : list.size();
    }

    /**
     * Checks whether the hsdis binary is available, working around a Windows bug in
     * JITWatch 1.7's {@code DisassemblyUtil.getDisassemblerFilePath()} where
     * {@code PATH} is split on {@code ":"} instead of {@link java.io.File#pathSeparator}.
     */
    private boolean isDisassemblerAvailableSafe(String binaryName) {
        try {
            if (DisassemblyUtil.isDisassemblerAvailable()) {
                return true;
            }
        } catch (Throwable ignored) {
            // Fall through to the Windows-safe lookup below.
        }

        if (binaryName == null || binaryName.isEmpty()) {
            return false;
        }

        String javaHome = System.getProperty("java.home", "");
        String[][] candidates = {
            {javaHome, "bin", binaryName},
            {javaHome, "bin", "server", binaryName},
            {javaHome, "lib", binaryName},
            {javaHome, "lib", "server", binaryName}
        };

        for (String[] parts : candidates) {
            try {
                if (Files.isRegularFile(Paths.get(parts[0],

                    Arrays.copyOfRange(parts, 1, parts.length)))) {
                    return true;
                }
            } catch (Throwable ignored) {
            }
        }

        String pathEnv = System.getenv("PATH");
        if (pathEnv != null) {
            for (String dir : pathEnv.split(Pattern.quote(File.pathSeparator))) {
                String trimmed = dir.trim();

                if (!trimmed.isEmpty()) {
                    try {
                        if (Files.isRegularFile(Paths.get(trimmed, binaryName))) {
                            return true;
                        }
                    } catch (Throwable ignored) {
                    }
                }
            }
        }

        return false;
    }
}

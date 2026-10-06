package com.observe.analysis.model;

import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serial;
import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;

/**
 * The "parser" piece of a JIT report: everything about the parse of one JIT log
 * file that is not tied to a specific compilation, class or tag — the log's
 * identity, the environment it was produced in, and how cleanly it parsed.
 *
 * <p>Populated by {@code JitReportBuilder.buildParserInfo(...)} after the log has
 * been parsed. Three sources feed it:</p>
 * <ul>
 *   <li>the {@code ILogParser} itself — VM command, parse-error flag, hidden-class
 *       warning, parsed classpath, split-log line counts;</li>
 *   <li>the read-only JIT data model — JDK version, log base timestamp;</li>
 *   <li>the parse-time listeners — parse errors and log messages, handed to the
 *       builder after parsing because they fire before the builder runs.</li>
 * </ul>
 *
 * <p>It also records environment facts that are not in the log at all
 * (disassembler availability), because a report is only trustworthy if it says
 * whether assembly could actually be shown.</p>
 *
 * <p>All state is private; access is via the Lombok-generated getters and
 * setters ({@code @Data}). The {@code final} list fields have getters only —
 * mutate them through the getter, e.g. {@code getParseErrors().addAll(...)}.</p>
 */
@Data
@NoArgsConstructor
public class ParserInfo implements Serializable {

    /**
     * Standard serialization version id.
     */
    @Serial
    private static final long serialVersionUID = 1L;

    /**
     * Display name of the JIT log file that was parsed (the uploaded filename,
     * never a server-local path), as passed to
     * {@code buildParserInfo}. Informational — identifies which log this piece
     * describes when several reports are compared. Null when unknown.
     */
    private String logFile;

    /**
     * The {@code java} command line that produced the log, reconstructed by
     * JITWatch from the log header ({@code ILogParser.getVMCommand()}).
     * Null when the header contains no recognizable command line
     * (e.g. trimmed or hand-made logs).
     */
    private String vmCommand;

    /**
     * Major version of the JDK that produced the log (8, 11, 17, ...), detected
     * by JITWatch while parsing ({@code IReadOnlyJITDataModel.getJDKMajorVersion()}).
     * 0 when the log carries no version information.
     */
    private int jdkMajorVersion;

    /**
     * Wall-clock start time of the log, in seconds since the epoch, taken from
     * the {@code time_ms} attribute of the {@code <hotspot_log>} tag
     * ({@code IReadOnlyJITDataModel.getBaseTimestamp()}; JITWatch divides the
     * millisecond attribute by 1000). The {@code stamp} of every event in the log
     * is relative to this moment. 0 when the log has no {@code <hotspot_log>} tag.
     */
    private long baseTimestamp;

    /**
     * Class locations JITWatch resolved while loading bytecode.
     * IReadOnlyJITDataModel in 1.7.0 exposes no located-class accessor (checked
     * getLocatedClasses / getClassLocations / PackageManager - none exist), so this
     * stays empty unless such an accessor appears in a later version.
     * Note this is different from {@link #classLocations}, which is the classpath
     * parsed out of the log itself.
     */
    private final List<String> locatedClasses = new ArrayList<>();

    /**
     * Parse errors recorded inside the JIT data model itself.
     * The 1.7.0 model exposes no such list; parser-level errors are reported
     * through {@link #parseErrors} instead. Intentionally empty until a JITWatch
     * version exposes them.
     */
    private final List<String> modelParseErrors = new ArrayList<>();

    /**
     * True when JITWatch could not parse the log cleanly
     * ({@code ILogParser.hasParseError()}) — e.g. unrecognized tags or truncated
     * content. When true, expect entries in {@link #parseErrors}.
     */
    private boolean hasParseError;

    /**
     * True when the log contains hidden/dynamic classes (Java 15+ lambdas and
     * friends) that JITWatch filtered out of the model, so the user should be
     * warned ({@code ILogParser.isHiddenClassWarningNeeded()}). Optional across
     * JITWatch versions — the builder tolerates its absence.
     */
    private boolean hiddenClassWarningNeeded;

    /**
     * The warning text to show when {@link #hiddenClassWarningNeeded} is true
     * ({@code ILogParser.getHiddenClassWarningMessage()}). Empty string when no
     * warning is needed.
     */
    private String hiddenClassWarning;

    /**
     * True when a HotSpot disassembler library (hsdis) was found and assembly
     * output can be displayed ({@code DisassemblyUtil.isDisassemblerAvailable()}).
     * False on machines without hsdis — {@link #assemblyLines} can still be
     * non-zero, the raw disassembly text is in the log either way.
     */
    private boolean assemblyAvailable;

    /**
     * File name JITWatch expects the disassembler library to have, e.g.
     * {@code hsdis-amd64.so} ({@code DisassemblyUtil.getDisassemblerFilename()}).
     */
    private String disassemblerFilename;

    /**
     * Directory JITWatch searches for the hsdis disassembler library
     * ({@code DisassemblyUtil.getDynamicLibraryPath()}).
     */
    private String disassemblerLibraryPath;

    /**
     * Classpath entries (jars and class directories) JITWatch parsed from the
     * log's class-loader lines, sorted alphabetically
     * ({@code ILogParser.getParsedClasspath().getClassLocations()}).
     * Empty when the log records no class locations.
     */
    private List<String> classLocations = new ArrayList<>();

    /**
     * Errors reported by the {@code ILogParseErrorListener} while parsing, one
     * {@code "title: body"} string per error. Collected during parsing and handed
     * to {@code JitReportBuilder.buildParserInfo(path, parseErrors, logMessages)}.
     * Empty when the log parsed cleanly.
     */
    private final List<String> parseErrors = new ArrayList<>();

    /**
     * Log and error entries reported by the parser's {@code ILogListener} while
     * parsing ({@code handleLogEntry} / {@code handleErrorEntry}). Collected
     * during parsing and handed to the builder like {@link #parseErrors}.
     * Surfaces parser-level warnings such as "No compiler thread set".
     */
    private final List<String> logMessages = new ArrayList<>();

    /**
     * Number of header lines — the non-tag preamble of the log, before the first
     * XML tag ({@code SplitLog.getHeaderLines().size()}). This is only the count;
     * the lines themselves are in {@link #header}.
     */
    private int headerLines;

    /**
     * Number of class-loader lines, e.g. {@code [Loaded java.lang.String from ...]}
     * ({@code SplitLog.getClassLoaderLines().size()}).
     */
    private int classLoaderLines;

    /**
     * Number of compilation-related lines: {@code task_queued}, {@code task},
     * {@code nmethod} and {@code task_done} tags
     * ({@code SplitLog.getCompilationLines().size()}).
     */
    private int compilationLines;

    /**
     * Number of assembly/disassembly output lines belonging to decoded nmethods
     * ({@code SplitLog.getAssemblyLines().size()}).
     */
    private int assemblyLines;

    /**
     * The header lines themselves with their position in the file, copied from
     * {@code SplitLog.getHeaderLines()}. Compare with {@link #headerLines},
     * which is only the count of this list.
     */
    private final List<HeaderLine> header = new ArrayList<>();
}

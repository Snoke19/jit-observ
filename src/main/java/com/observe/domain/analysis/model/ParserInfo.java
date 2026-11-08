package com.observe.domain.analysis.model;

import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.IOException;
import java.io.ObjectInputStream;
import java.io.Serial;
import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;

/**
 * The "parser" piece of a JIT report: everything about the parse of one JIT log
 * file that is not tied to a specific compilation, class or tag — the log's
 * identity, the environment it was produced in, and how cleanly it parsed.
 *
 * <p>Populated by {@code ParserInfoExtractor.buildParserInfo(...)} after the log has
 * been parsed. Three sources feed it:</p>
 * <ul>
 *   <li>the {@code ILogParser} itself — main class, parse-error flag, hidden-class
 *       warning, parsed classpath, split-log line counts;</li>
 *   <li>the read-only JIT data model — JDK version, log base timestamp,
 *       end-of-log tag, classes registered during parsing;</li>
 *   <li>the parse-time listeners — parse errors and log messages, handed to the
 *       builder after parsing because they fire before the builder runs.</li>
 * </ul>
 *
 * <p>Deliberately not carried here: the raw log header (it contains the
 * producer's full JVM arguments, system properties and filesystem paths), the
 * JVM argument list, and any compilation-, inlining-, code-cache- or
 * timeline-level data — those belong to separate report sections or nowhere.</p>
 *
 * <p>All state is private; access is via the Lombok-generated getters and
 * setters ({@code @Data}). The {@code final} list fields have getters only —
 * mutate them through the getter, e.g. {@code getModelClasses().addAll(...)}.</p>
 *
 * <p><strong>Serialization compatibility.</strong> {@code serialVersionUID} is
 * kept at {@code 1L} so reports written by earlier model versions still
 * deserialize: fields the earlier versions had that this model no longer does
 * ({@code vmCommand}, {@code locatedClasses}, {@code modelParseErrors}, the raw
 * {@code header} list) are silently discarded by the stream reader, and fields
 * this version added are left at their defaults. Because field initializers do
 * not run during deserialization, {@link #readObject} normalizes what must not
 * be null: the {@code modelClasses} list is reset to empty, and the required
 * parser environment fields get the {@code "Unknown"} fallback. Stale reports
 * read back with empty {@code mainClass}/{@code modelClasses},
 * {@code "Unknown"} parser environment values and {@code vmVersion} null — the
 * established recovery is to delete the session and re-upload the log.</p>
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
     * Fallback for parser environment fields ({@link #parserName},
     * {@link #parserVersion}, {@link #logFormat}) on reports written by
     * application versions that did not yet record them. The OpenAPI contract
     * declares these fields as required non-null strings, so a stale report is
     * normalized instead of serving nulls.
     */
    private static final String UNKNOWN_PARSER_METADATA = "Unknown";

    /**
     * Display name of the JIT log file that was parsed (the uploaded filename,
     * never a server-local path), as passed to
     * {@code buildParserInfo}. Informational — identifies which log this piece
     * describes when several reports are compared. Null when unknown.
     */
    private String logFile;

    /**
     * The main class / launcher target recorded in the log header's
     * {@code <vm_arguments><command>} element ({@code ILogParser.getVMCommand()}).
     * This is <em>not</em> the full {@code java} command line: JVM arguments are
     * in the header's {@code <args>} element and are deliberately never exposed
     * (they may contain secrets). Null when the header contains no
     * {@code <command>} element (e.g. trimmed or hand-made logs).
     */
    private String mainClass;

    /**
     * The {@code <release>} text from the log header's {@code <vm_version>}
     * block, extracted application-side from the raw header lines (JITWatch
     * 1.7.0 keeps no typed accessor for it). Identifies the exact JVM build
     * that produced the log, e.g. {@code 27.0.1.0.3+1-2}. Null when the header
     * has no {@code <vm_version><release>} block.
     */
    private String vmVersion;

    /**
     * Name of the parser that produced this report — the constant
     * {@code ParserInfoExtractor.PARSER_NAME} ("JITWatch") on reports written
     * by this application version, or {@code "Unknown"} on reports written
     * before this field existed.
     */
    private String parserName;

    /**
     * Version of the parser that produced this report — the constant
     * {@code ParserInfoExtractor.PARSER_VERSION} ("1.7.0") on reports written
     * by this application version, or {@code "Unknown"} on reports written
     * before this field existed.
     */
    private String parserVersion;

    /**
     * Display name of the log format actually used to parse this log
     * ("HotSpot LogCompilation" — the format is selected per request via the
     * {@code logFormat} upload field and defaults to HotSpot), or
     * {@code "Unknown"} on reports written before this field existed.
     */
    private String logFormat;

    /**
     * Major version of the JDK that produced the log (8, 11, 17, ...), detected
     * by JITWatch while parsing ({@code IReadOnlyJITDataModel.getJDKMajorVersion()}).
     * 0 when the log carries no version information.
     */
    private int jdkMajorVersion;

    /**
     * Wall-clock start time of the log, in <em>milliseconds</em> since the
     * epoch, taken from the {@code time_ms} attribute of the
     * {@code <hotspot_log>} tag ({@code IReadOnlyJITDataModel.getBaseTimestamp()};
     * JITWatch converts the attribute value through its seconds-based stamp
     * parser and back, which leaves the millisecond value unchanged). The
     * {@code stamp} of every event in the log is relative to this moment. 0
     * when the log has no {@code time_ms} attribute.
     */
    private long baseTimestamp;

    /**
     * True when the parsed model contains the log's {@code <hotspot_log_done>}
     * tag ({@code IReadOnlyJITDataModel.getEndOfLogTag() != null}) — the marker
     * the JVM writes at the very end of a complete {@code -XX:+LogCompilation}
     * log. False when the marker is absent. Absence may indicate a truncated
     * log, but it is not proof of truncation: it can also result from other
     * reasons the marker was never written (e.g. an abrupt VM termination, or
     * tag shapes the parser cannot model).
     *
     * <p>False does <em>not</em> imply {@link #hasParseError}: a truncated log
     * can still be syntactically parsed, and everything up to the truncation is
     * reported normally. The two flags are independent signals.</p>
     */
    private boolean parseCompleted;

    /**
     * Number of header lines retained by JITWatch — the log preamble from the
     * {@code <?xml} declaration up to (but excluding) the {@code <tty>} tag
     * ({@code SplitLog.getHeaderLines().size()}). This includes the
     * {@code <vm_version>} and {@code <vm_arguments>} blocks. Only the count is
     * kept; the lines themselves are never persisted or exposed, because the
     * header carries the producer's JVM arguments, system properties and
     * filesystem paths.
     */
    private int headerLines;

    /**
     * Number of class-loading records found in the log, e.g.
     * {@code [Loaded java.lang.String from ...]}
     * ({@code SplitLog.getClassLoaderLines().size()}). Zero is normal on
     * JDK 9+ logs ({@code -XX:+TraceClassLoading} no longer exists and a run
     * that touches only CDS-archived classes logs no class-load events); it is
     * not a parse problem.
     */
    private int classLoaderLines;

    /**
     * Number of compilation-related lines: {@code task_queued}, {@code task},
     * {@code nmethod} and {@code task_done} tags
     * ({@code SplitLog.getCompilationLines().size()}). A line count, not a
     * count of compilations.
     */
    private int compilationLines;

    /**
     * Number of assembly/disassembly output lines belonging to decoded nmethods
     * ({@code SplitLog.getAssemblyLines().size()}). A line count; it does not
     * prove decoded instructions are present, and it says nothing about
     * hsdis availability on the machine that parses the log.
     */
    private int assemblyLines;

    /**
     * Producer-side classpath locations originating from the JVM/log. Entries
     * may be absolute or relative paths; absolute entries can reveal details
     * of the producer's filesystem and environment. Two possible sources:
     * <ol>
     *   <li>locations JITWatch parsed from the log's {@code [Loaded <class>
     *       from <url>]} lines ({@code ILogParser.getParsedClasspath()}
     *       .getClassLocations(), URL-decoded) — only present on logs that
     *       recorded class loading (older JDKs). JITWatch deduplicates these
     *       (a set) and returns them alphabetically sorted;</li>
     *   <li>when those are empty, the {@code java.class.path=} property read
     *       application-side from the header's {@code <properties>} block:
     *       surrounding whitespace trimmed, blank entries and {@code .}
     *       dropped, duplicates skipped keeping the first occurrence, source
     *       order preserved.</li>
     * </ol>
     * These are paths from the machine that <em>produced</em> the log. They are
     * not verified to exist on the analysis server and are never mixed with the
     * class locations configured on the server for class resolution.
     * Empty when neither source yields entries.
     */
    private List<String> classLocations = new ArrayList<>();

    /**
     * Fully-qualified names of every class JITWatch registered in its model
     * while parsing ({@code PackageManager} root-package walk, sorted
     * alphabetically). Registration happens for classes observed in the log —
     * it does <em>not</em> mean bytecode was found for the class
     * ({@code MetaClass.isMissingDef()} / {@code hasClassBytecode()} can still
     * be false). Not a list of JAR or directory locations; see
     * {@link #classLocations} for those.
     *
     * <p>Not {@code final} because field initializers do not run during
     * deserialization: streams written before this field existed would leave it
     * null (the other list fields are present in every stream ever written, so
     * they can stay final). {@link #readObject} resets it to an empty list —
     * keep that in sync when adding further list fields.</p>
     */
    private List<String> modelClasses = new ArrayList<>();

    /**
     * True when JITWatch could not parse the log cleanly
     * ({@code ILogParser.hasParseError()}) — e.g. unrecognized tags or truncated
     * content. When true, expect entries in {@link #parseErrors}. Independent
     * of {@link #parseCompleted}.
     */
    private boolean hasParseError;

    /**
     * Errors reported by the {@code ILogParseErrorListener} while parsing, one
     * {@code "title: body"} string per error. Collected during parsing and handed
     * to {@code ParserInfoExtractor.buildParserInfo(path, parseErrors, logMessages)}.
     * Parser-generated diagnostic text; it can quote log tags (method names,
     * addresses) but not the header's property values. Empty when the log
     * parsed cleanly.
     */
    private final List<String> parseErrors = new ArrayList<>();

    /**
     * Log and error entries reported by the parser's {@code ILogListener} while
     * parsing ({@code handleLogEntry} / {@code handleErrorEntry}, the latter
     * prefixed {@code "ERR: "}). Collected during parsing and handed to the
     * builder like {@link #parseErrors}. Surfaces parser-level warnings such as
     * "No compiler thread set" or "Missing Compiler attribute". Parser-generated
     * diagnostic text, not raw log lines. Empty when none.
     */
    private final List<String> logMessages = new ArrayList<>();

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
     * Field initializers do not run during deserialization, so a stream written
     * by an earlier model version leaves fields it did not contain at their
     * JVM defaults (null / zeroed). Normalize what must not be null:
     *
     * <ul>
     *   <li>{@code modelClasses} — the only list field absent from streams
     *       written before this model version (see its javadoc);</li>
     *   <li>{@code parserName}, {@code parserVersion}, {@code logFormat} —
     *       required non-null by the API contract; legacy reports get the
     *       {@link #UNKNOWN_PARSER_METADATA} fallback instead of their real
     *       values. Existing non-null values are never overwritten.</li>
     * </ul>
     * Keep this in sync when adding further fields.
     */
    @Serial
    private void readObject(ObjectInputStream in) throws IOException, ClassNotFoundException {
        in.defaultReadObject();
        if (modelClasses == null) modelClasses = new ArrayList<>();
        if (parserName == null) parserName = UNKNOWN_PARSER_METADATA;
        if (parserVersion == null) parserVersion = UNKNOWN_PARSER_METADATA;
        if (logFormat == null) logFormat = UNKNOWN_PARSER_METADATA;
    }
}

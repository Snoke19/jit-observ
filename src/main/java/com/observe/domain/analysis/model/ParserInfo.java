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
 * identity, the environment it was produced in, how cleanly it parsed, and the
 * class/source locations involved in resolution.
 *
 * <p>Populated by {@code ParserInfoExtractor.buildParserInfo(...)} after the log has
 * been parsed. Three sources feed it:</p>
 * <ul>
 *   <li>the {@code ILogParser} itself — main class, parse-error flag, hidden-class
 *       warning, logged classpath, split-log line counts;</li>
 *   <li>the read-only JIT data model — JDK version, log base timestamp,
 *       end-of-log tag, classes registered during parsing;</li>
 *   <li>the parse-time listeners and the request configuration — the
 *       {@link com.observe.domain.analysis.parser.ParseCollector} diagnostics and
 *       the {@code SessionParserConfigurer.ResolvedLocations}, handed to the
 *       builder after parsing because they are established before/while the
 *       builder runs.</li>
 * </ul>
 *
 * <p><strong>Parser health vs analysis completeness.</strong> The fields separate
 * the two: {@link #hasParseError}/{@link #parseErrors} and {@link #parseCompleted}
 * describe how cleanly the log itself parsed, while {@link #modelClasses},
 * {@link #configuredClassLocations} and {@link #configuredSourceLocations} describe
 * what could be resolved. A clean parse ({@code hasParseError == false}) does
 * <em>not</em> imply complete analysis: with no configured class locations the
 * model still registers JDK classes only, and {@code MetaClass} entries in
 * {@link #modelClasses} do not imply their bytecode was found. Conversely,
 * resolution limitations (a {@code ClassNotFoundException} during model building)
 * are warnings on {@link #parserWarnings}, not parse errors.</p>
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
 * {@code header} list, {@code classLocations}, {@code logMessages}) are silently
 * discarded by the stream reader, and fields this version added are left at their
 * defaults. Because field initializers do not run during deserialization,
 * {@link #readObject} normalizes what must not be null: every list field is reset
 * to empty, and the required parser environment fields get the {@code "Unknown"}
 * fallback. Stale reports read back with empty class-location and diagnostic
 * lists, empty {@code mainClass}/{@code modelClasses} and {@code "Unknown"}
 * parser environment values — the established recovery is to delete the session
 * and re-upload the log.</p>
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
     * filesystem paths. One of the four mutually exclusive SplitLog categories
     * summed by {@link #getTotalClassifiedLines()}.
     */
    private int headerLines;

    /**
     * Number of class-loading records found in the log, i.e. lines starting
     * with {@code [Loaded}, e.g. {@code [Loaded java.lang.String from ...]}
     * ({@code SplitLog.getClassLoaderLines().size()}). Zero is normal on
     * JDK 9+ logs ({@code -XX:+TraceClassLoading} no longer exists and a run
     * that touches only CDS-archived classes logs no class-load events); it is
     * not a parse problem. One of the four mutually exclusive SplitLog
     * categories summed by {@link #getTotalClassifiedLines()}.
     */
    private int classLoaderLines;

    /**
     * Number of XML tag lines JITWatch filed under its compilation category —
     * every post-header line starting with {@code <}, including non-compilation
     * tags such as {@code <writer} and the closing {@code </hotspot_log>}
     * ({@code SplitLog.getCompilationLines().size()}). A classified-line count:
     * it is neither a count of compilations nor of {@code <task>} elements.
     * One of the four mutually exclusive SplitLog categories summed by
     * {@link #getTotalClassifiedLines()}.
     */
    private int compilationLines;

    /**
     * Number of lines inside decoded-nmethod blocks JITWatch filed under its
     * assembly category ({@code SplitLog.getAssemblyLines().size()}). A
     * classified-line count; it does not prove decoded instructions are
     * present, and it says nothing about hsdis availability on the machine that
     * parses the log. One of the four mutually exclusive SplitLog categories
     * summed by {@link #getTotalClassifiedLines()}.
     */
    private int assemblyLines;

    /**
     * Classpath locations JITWatch derived from the <em>log content</em> — paths
     * of the machine that <em>produced</em> the log, not of the analysis server.
     * Entries may be absolute or relative; absolute entries can reveal details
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
     * These are not verified to exist on the analysis server and never include
     * the server-side request configuration — see
     * {@link #configuredClassLocations} for that. Empty when neither source
     * yields entries.
     */
    private List<String> loggedClassLocations = new ArrayList<>();

    /**
     * Server-side class locations configured for this parse via the request's
     * {@code classLocations} field plus discovered class-dump directories under
     * the artifacts directory ({@code SessionParserConfigurer.ResolvedLocations
     * .classLocations()}, already validated, resolved and deduplicated). These
     * are the locations JITWatch was told to resolve application bytecode from
     * on the analysis server. Empty when none were configured — which usually
     * means application classes could not be resolved (see the session
     * warning), not a parse error.
     */
    private List<String> configuredClassLocations = new ArrayList<>();

    /**
     * Server-side source locations configured for this parse via the request's
     * {@code sourceLocations} field plus the JDK {@code src.zip}, when the
     * optional JDK-source enrichment found one
     * ({@code SessionParserConfigurer.ResolvedLocations.sourceLocations()}).
     * Empty when none were configured — source viewing is simply unavailable,
     * which is not a parse failure and does not warn on its own: source lookup
     * is opt-in. Only when JDK sources were requested but could not be
     * resolved does a warning appear on {@link #configurationWarnings}.
     */
    private List<String> configuredSourceLocations = new ArrayList<>();

    /**
     * Warnings generated while resolving the parser configuration for this
     * parse ({@code SessionParserConfigurer.ResolvedLocations.warnings()}),
     * e.g. "No class locations were configured..." or "JDK sources requested,
     * but no readable src.zip was found...". These describe the analysis
     * configuration, not the parse, and are kept in their own list so their
     * origin stays distinguishable from the JITWatch diagnostics ({@link
     * #parserWarnings}, {@link #parseErrors}). The session status is derived
     * from exactly these values plus the parser diagnostics, so a WARN status
     * always has a matching entry in this report. Empty when the configuration
     * resolved without warnings.
     *
     * <p>Not {@code final}: absent from streams written before this field
     * existed; {@link #readObject} resets it to an empty list.</p>
     */
    private List<String> configurationWarnings = new ArrayList<>();

    /**
     * Fully-qualified names of every class JITWatch registered in its model
     * while parsing ({@code PackageManager} root-package walk, sorted
     * alphabetically). Registration happens for classes observed in the log —
     * it does <em>not</em> mean bytecode was found for the class
     * ({@code MetaClass.isMissingDef()} / {@code hasClassBytecode()} can still
     * be false). Not a list of JAR or directory locations; see
     * {@link #loggedClassLocations} and {@link #configuredClassLocations} for
     * those.
     *
     * <p>Not {@code final} because field initializers do not run during
     * deserialization: streams written before this field existed would leave it
     * null. {@link #readObject} resets it to an empty list — keep that in sync
     * when adding further list fields.</p>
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
     * Parse errors reported through the {@code ILogParseErrorListener}, one
     * {@code "title: body"} string. In JITWatch 1.7.0 this fires at most once,
     * after parsing, and only when {@link #hasParseError} is set. Collected
     * during parsing by the {@code ParseCollector} and handed to the builder
     * afterwards. Empty unless the parse failed.
     */
    private final List<String> parseErrors = new ArrayList<>();

    /**
     * Non-fatal parser diagnostics (severity: WARNING) reported through the
     * {@code ILogListener} error channel — entries the parser logged via
     * {@code handleErrorEntry} while continuing to parse: unresolvable members,
     * ClassNotFoundException/NoClassDefFoundError during model building,
     * "Unexpected/Missing Compiler attribute", the hidden-class notice. Stored
     * verbatim (no prefix); severity comes from the listener method that fired,
     * not from message text. Collected during parsing by the
     * {@code ParseCollector}. These are analysis/resolution limitations, not
     * parse errors — see {@link #parseErrors} for those.
     *
     * <p>Not {@code final}: absent from streams written before this field
     * existed; {@link #readObject} resets it to an empty list.</p>
     */
    private List<String> parserWarnings = new ArrayList<>();

    /**
     * Informational parser messages (severity: INFO) reported through the
     * {@code ILogListener} log channel — progress entries such as
     * {@code "Adding configured classpath: ..."}. Normal operation, not parsing
     * problems. Stored verbatim, in the order they occurred.
     *
     * <p>Not {@code final}: absent from streams written before this field
     * existed; {@link #readObject} resets it to an empty list.</p>
     */
    private List<String> parserMessages = new ArrayList<>();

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
     * Total number of log lines JITWatch classified into one of its four
     * mutually exclusive {@code SplitLog} categories:
     * {@link #headerLines} + {@link #classLoaderLines} + {@link #compilationLines}
     * + {@link #assemblyLines}. Computed, never stored, so it cannot drift from
     * the four counts. Lines JITWatch did not classify (blank lines, CDATA
     * scaffolding, {@code @}-prefixed stamps, unmatched tty lines) are in no
     * category and not counted.
     *
     * <p>Derived getter (not a serialized field): Java serialization ignores
     * it, and it always stays arithmetically consistent with the four counts.</p>
     */
    public int getTotalClassifiedLines() {
        return headerLines + classLoaderLines + compilationLines + assemblyLines;
    }

    /**
     * Field initializers do not run during deserialization, so a stream written
     * by an earlier model version leaves fields it did not contain at their
     * JVM defaults (null / zeroed). Normalize what must not be null:
     *
     * <ul>
     *   <li>every list field absent from older streams — {@code modelClasses},
     *       {@code loggedClassLocations}, {@code configuredClassLocations},
     *       {@code configuredSourceLocations}, {@code configurationWarnings},
     *       {@code parserWarnings}, {@code parserMessages} — is reset to
     *       empty;</li>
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
        if (loggedClassLocations == null) loggedClassLocations = new ArrayList<>();
        if (configuredClassLocations == null) configuredClassLocations = new ArrayList<>();
        if (configuredSourceLocations == null) configuredSourceLocations = new ArrayList<>();
        if (configurationWarnings == null) configurationWarnings = new ArrayList<>();
        if (parserWarnings == null) parserWarnings = new ArrayList<>();
        if (parserMessages == null) parserMessages = new ArrayList<>();
        if (parserName == null) parserName = UNKNOWN_PARSER_METADATA;
        if (parserVersion == null) parserVersion = UNKNOWN_PARSER_METADATA;
        if (logFormat == null) logFormat = UNKNOWN_PARSER_METADATA;
    }
}

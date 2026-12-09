package com.observe.domain.analysis.model.methods;

import lombok.*;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

/**
 * One JIT compilation attempt executed by a compiler thread, represented by a HotSpot
 * {@code -XX:+LogCompilation} {@code <task>...</task>} element together with its closing
 * {@code <task_done>} record.
 *
 * <p><strong>A task is one compilation attempt</strong> — not the lifetime of a Java method,
 * and not the lifetime of the resulting machine code. A single method may be compiled
 * multiple times over the lifetime of a JVM (for example, first by C1, later by C2, and
 * separately for OSR); each attempt has its own {@link #compileId}.
 *
 * <p>Related records ({@code <task_queued>}/{@code <queued_task>}, {@code <task_done>},
 * {@code <nmethod>}, {@code <make_not_entrant>}, {@code <uncommon_trap>}, …) are not
 * guaranteed to be nested inside the {@code <task>} element in the raw XML, and are not
 * guaranteed to be present in every log. Correlate them by {@link #compileId} where the
 * record carries it.
 *
 * <p>Successful completion of a compilation task ({@link #taskSuccess} = {@code true}) does
 * not mean the generated code remains entrant or valid forever. Task completion, nmethod
 * installation, and the later entrant / not-entrant / zombie lifecycle are separate
 * concerns.
 *
 * <p>The {@code LogCompilation} format is an implementation-level diagnostic, not a stable
 * cross-version protocol. Attribute presence and semantics vary by JDK version, build,
 * compiler, and compilation mode. Treat an absent attribute as unknown / not emitted, not
 * as zero.
 */
@Getter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CompilationEntry {

    private static final String FAILURE_TAG = "failure";
    private static final String REASON_ATTRIBUTE = "reason";

    /**
     * JITWatch-defined failure reason string; not a HotSpot-defined value.
     *
     * @see #isStale()
     */
    private static final String STALE_TASK_REASON = "stale task";

    /**
     * attribute: {@code compile_id}
     * <p>
     * HotSpot assigns this identifier when the compilation request is enqueued. It correlates
     * the request/task with related log records carrying the same ID. It is unique within the
     * JVM log/run, not across separate JVM runs.
     *
     * <p>The same attribute name also appears on other records (for example
     * {@code <task_queued>}, {@code <nmethod>}, {@code <uncommon_trap>}); here it identifies
     * the task described by this entry.
     */
    private String compileId;

    /**
     * attribute: {@code compile_kind}
     * <p>
     * Identifies a special compilation kind when present. {@code osr} marks an On-Stack
     * Replacement compilation; {@code c2n} marks a C2-to-native wrapper compilation used for
     * calls to JNI methods in the referenced HotSpot format. Standard method-entry JIT
     * compilations commonly omit this attribute, in which case the field is {@code null}.
     * Other values, including AOT-related values (for example {@code AP}, {@code A}) in some
     * builds, vary by JDK/build and must be checked against that JVM's implementation; only
     * values represented by {@link CompilationKind} are captured here.
     */
    private CompilationKind compilationKind;

    /**
     * attribute: {@code osr_bci}
     * <p>
     * Bytecode index at which the OSR-compiled version can be entered. It identifies a
     * position in the method's bytecode, typically a loop/back-edge location; it is not a
     * source-code line number.
     *
     * <p>Present only when {@link #compilationKind} is {@link CompilationKind#OSR}.
     */
    private Integer osrBci;

    /**
     * attribute: {@code level}
     * <p>
     * HotSpot compilation tier assigned to this task. In the standard tiered configuration,
     * level 1 is the simplest C1 tier, level 2 is C1 with limited profiling, level 3 is C1
     * with full profiling, and level 4 is the highest optimizing C2 tier. Read
     * {@link #compiler} as well.
     *
     * <p>Important: some HotSpot versions omit {@code level} when the task uses the highest
     * compilation level, so an absent attribute (and therefore a {@code null} field) does not
     * always mean the level is unknown.
     */
    private Level level;

    /**
     * attribute: {@code compiler}
     * <p>
     * Name of the compiler implementation executing this task, commonly {@code C1} or
     * {@code C2}. It identifies the compiler, not the language or framework of the target
     * method.
     *
     * <p>The same attribute name also appears on {@code <nmethod>} and {@code <uncommon_trap>}
     * records; here it describes the compiler that executed this task.
     */
    private Compiler compiler;

    /**
     * attribute: {@code bytes}
     * <p>
     * Number of bytecodes in the target method's bytecode array. It is not source-file size,
     * generated native-code size, or the combined bytecode size of inlined callees.
     */
    private Long bytes;

    /**
     * attribute: {@code count}
     * <p>
     * Method invocation-counter value sampled <em>when the task starts</em> (i.e. from the
     * opening {@code <task>} element). HotSpot uses this counter as a compilation heuristic,
     * not as an exact lifetime call count. Concurrent updates and VM counter
     * resets/adjustments can make it inaccurate; the value can even decrease.
     *
     * <p>The attribute name {@code count} also appears on {@code <task_done>}, where it is a
     * second reading sampled at completion. That completion-time value is not lifted into a
     * dedicated field on this class; read it from
     * {@link CompilationTags#getTaskDone()} if needed. Do not add the two readings together,
     * and do not confuse either with {@link #iicount}.
     */
    private Long count;

    /**
     * tag: {@code <task_done>}, attribute: {@code backedge_count}
     * <p>
     * The back-edge counter is emitted on {@code <task_done>} and only when its value is
     * non-zero, so absence in the log does not necessarily mean zero. It is <em>not</em>
     * normally an attribute of the opening {@code <task>} element in the referenced HotSpot
     * implementation.
     *
     * <p>It reflects VM-tracked backward-branch activity, typically associated with loops; it
     * is not an exact count of source-level loop iterations.
     */
    private Long backEdgeCount;

    /**
     * attribute: {@code iicount}
     * <p>
     * Separate interpreter invocation count maintained by HotSpot profiling support. It is
     * not the same counter as {@link #count}; concurrent updates can make it inexact, but it
     * is not reset in the same way and is generally a more stable estimate of interpreted
     * invocations. It does not count executions that bypass the interpreter.
     */
    private Long iicount;

    /**
     * tag: {@code <task>}, attribute: {@code blocking}
     * <p>
     * Whether the thread that requested compilation must wait for this task to finish before
     * continuing. {@code blocking='1'} explicitly means it waits. In the referenced HotSpot
     * writer the attribute is emitted only when blocking is true, so absence normally means a
     * non-blocking/background request; do not expect an explicit {@code blocking='0'}.
     * {@code -Xbatch} or {@code -XX:-BackgroundCompilation} makes compilation requests wait.
     *
     * <p>In this model the field is {@code null} when the attribute is absent in the log,
     * which normally indicates a non-blocking/background request. It is intentionally a
     * {@link Boolean} (not a primitive) to preserve the distinction between "absent" and
     * "present but false".
     */
    private Boolean blocking;

    /**
     * tag: {@code <task_done>}, attribute: {@code success}
     * <p>
     * Task result: {@code 1} means the compilation succeeded; {@code 0} means it failed.
     * <p>
     * When a task fails, HotSpot may also emit a {@code <failure reason='...'>} record inside
     * the task; use {@link #getFailureReason()} rather than guessing from the boolean alone.
     */
    private Boolean taskSuccess;

    /**
     * tag: {@code <task_done>}, attribute: {@code nmsize}
     * <p>
     * Number of bytes of machine-code instructions produced by the compilation, taken from
     * the resulting nmethod's instruction-content size in the referenced HotSpot
     * implementation. It is <em>not</em> total Code Cache allocation: metadata, stubs,
     * alignment, and other storage are excluded.
     *
     * <p>Note that {@code <task_done>} and {@code <nmethod>} are separate records; presence
     * of this size does not imply the corresponding {@code <nmethod>} record was captured in
     * the log (see {@link #isEmitted()}).
     */
    private Long nativeSize;

    /**
     * Correlated log records grouped by this task's {@link #compileId}.
     *
     * <p>This grouping is a convenience of the model, not a mirror of XML nesting: in the raw
     * XML the {@code <nmethod>} and queue records are not necessarily nested inside
     * {@code <task>}, and queue-record tag names vary by HotSpot version (for example
     * {@code <queued>} vs {@code <queued_task>}). The {@code <task_done>} record is treated
     * here as a sibling of {@code <task>} for ease of access, although in common output it is
     * a child of {@code <task>}.
     *
     * <p>Only {@code success}, {@code nmsize}, and {@code backedge_count} from
     * {@code <task_done>} are lifted into typed fields on this class; other attributes remain
     * accessible through {@link TagData#getAttributes()}.
     */
    @Builder.Default
    private CompilationTags tags = new CompilationTags();

    /**
     * Returns {@link TagData#getStampSeconds()} of {@code tag}, or {@code null} if {@code tag} is {@code null}.
     */
    private static Double stampOf(TagData tag) {
        return tag == null ? null : tag.getStampSeconds();
    }

    /**
     * Convenience: {@code true} iff {@link #compilationKind} is {@link CompilationKind#OSR}.
     */
    public boolean isOsr() {
        return compilationKind == CompilationKind.OSR;
    }

    /**
     * Convenience: {@code true} iff {@link #compilationKind} is {@link CompilationKind#C2N}.
     */
    public boolean isC2n() {
        return compilationKind == CompilationKind.C2N;
    }

    /**
     * {@code true} iff an {@code <nmethod>} record correlated with this task was observed in
     * the log.
     *
     * <p>This only indicates that a native-method record was emitted. It does <em>not</em>
     * imply that the compiled code is currently entrant or live; entrancy / deoptimization
     * are separate lifecycle events (for example {@code <make_not_entrant>}).
     */
    public boolean isEmitted() {
        return tags != null && tags.getNmethod() != null;
    }

    /**
     * {@code true} iff a {@code <task_done>} record correlated with this task was observed
     * in the log.
     */
    public boolean isFinished() {
        return tags != null && tags.getTaskDone() != null;
    }

    /**
     * Returns the {@code reason} attribute of the task's {@code <failure>} child, trimmed,
     * or {@code null} if no failure record is present or its reason is blank.
     *
     * <p>Prefer this over inferring the cause from {@link #taskSuccess} alone.
     */
    public String getFailureReason() {
        TagData failure = getFailureTag();
        if (failure == null || failure.getAttributes() == null) {
            return null;
        }

        String reason = failure.getAttributes().get(REASON_ATTRIBUTE);
        return reason == null || reason.isBlank() ? null : reason.trim();
    }

    /**
     * {@code stamp} of the queue record, in seconds relative to JVM startup; {@code null} if
     * no queue record was captured.
     *
     * <p>This is <em>not</em> wall-clock time. Do not label the interval between this value
     * and {@link #getStartSeconds()} as "queue wait" unless the queue record's semantics are
     * understood for the target JDK and version.
     */
    public Double getQueuedSeconds() {
        return stampOf(tags == null ? null : tags.getTaskQueued());
    }

    /**
     * {@code stamp} of the opening {@code <task>} element, in seconds relative to JVM
     * startup; {@code null} if absent.
     *
     * <p>This is <em>not</em> wall-clock time.
     */
    public Double getStartSeconds() {
        return stampOf(tags == null ? null : tags.getTask());
    }

    /**
     * {@code stamp} of the {@code <nmethod>} record, in seconds relative to JVM startup;
     * {@code null} if absent.
     *
     * <p>This is <em>not</em> wall-clock time. Do not label the interval between
     * {@link #getStartSeconds()} and this value as "compile duration" unless both events are
     * defined and available; concurrent compiler threads can also make the interval overlap
     * with unrelated work.
     */
    public Double getEmitSeconds() {
        return stampOf(tags == null ? null : tags.getNmethod());
    }

    /**
     * {@code true} iff the task's {@code <failure>} record carries the JITWatch-defined
     * reason string {@code "stale task"}.
     *
     * <p>This string is a JITWatch / domain convention, not a HotSpot-defined value; the raw
     * {@code reason} attribute is preserved as-is by {@link #getFailureReason()}.
     */
    public boolean isStale() {
        return STALE_TASK_REASON.equals(getFailureReason());
    }

    private TagData getFailureTag() {
        TagData task = tags == null ? null : tags.getTask();
        if (task == null || task.getChildren() == null) return null;

        return task.getChildren().stream()
            .filter(child -> child != null && FAILURE_TAG.equals(child.getTagName()))
            .findFirst()
            .orElse(null);
    }

    /**
     * Bag of raw records correlated with a single {@link CompilationEntry}, keyed by
     * {@code compile_id}. Fields are {@code null} when the corresponding record was not
     * present in the log.
     */
    @Getter
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class CompilationTags {
        private TagData taskQueued;
        private TagData task;
        private TagData nmethod;
        private TagData taskDone;
    }

    /**
     * Minimal representation of one parsed XML element from the LogCompilation output.
     */
    @Getter
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class TagData {

        private String tagName;

        /**
         * {@code stamp} attribute of this element, in seconds relative to JVM startup; {@code null} if absent.
         */
        private Double stampSeconds;

        @Getter(AccessLevel.NONE)
        private Map<String, String> attributes;

        @Getter(AccessLevel.NONE)
        @Builder.Default
        private List<TagData> children = new ArrayList<>();

        /**
         * Reconstructed XML from the parsed JITWatch tag, not original log text.
         */
        private String reconstructedXml;

        public Map<String, String> getAttributes() {
            return attributes == null ? Map.of() : Collections.unmodifiableMap(attributes);
        }

        public List<TagData> getChildren() {
            return children == null ? List.of() : Collections.unmodifiableList(children);
        }
    }
}
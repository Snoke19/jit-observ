package com.observe.domain.analysis.model.methods;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CompilationEntry {

    private String compileId;

    /**
     * Compiler tier reported on the {@code <task>}, or {@code null} if absent/unknown.
     * Staleness is tracked separately in {@link #stale}.
     */
    private Compiler compiler;
    private CompilationKind compilationKind;

    private Level level;

    private Integer nativeSize;
    private Long iicount;

    private Double queuedSeconds;
    private Double startSeconds;
    private Double emitSeconds;

    private boolean emitted;
    private boolean hasTaskTag;
    private boolean hasNMethodTag;
    private boolean finished;

    /**
     * A {@code <failure/>} child element was present inside the {@code <task>} block.
     * <p>Raw structural fact, not a verdict. HotSpot normally emits it only when the
     * compilation failed, but it is preserved as-is so that anomalies can be detected
     * later via {@link #hasAnomalousFailureSignal()}.
     */
    private boolean hasFailureTag;

    /**
     * JITWatch's {@code CompilationUtil.isStaleTask} matched {@code reason="stale"}.
     */
    private boolean stale;

    /**
     * Raw {@code task_done success} attribute value; {@code null} means it was not
     * reported in the log. This is the authoritative source of the final verdict.
     */
    private Boolean success;

    private Double lastEventAtMs;

    public boolean isOsr() {
        return compilationKind == CompilationKind.OSR;
    }

    public boolean isC2n() {
        return compilationKind == CompilationKind.C2N;
    }

    /**
     * Final verdict for this compilation attempt.
     * <p>{@code task_done success} is authoritative when present; {@code <failure/>}
     * is used only as a fallback when {@code task_done} is missing.
     */
    public boolean isFailed() {
        if (success != null) {
            return !success;
        }
        return hasFailureTag;
    }

    /**
     * Any failure signal at all, regardless of the final verdict.
     * Useful for diagnostics and log auditing.
     */
    public boolean hasFailureIndication() {
        return hasFailureTag || Boolean.FALSE.equals(success);
    }

    /**
     * {@code false} when neither {@code task_done} nor {@code <failure/>} was observed,
     * i.e. the outcome cannot be determined from the log.
     */
    public boolean hasKnownOutcome() {
        return success != null || hasFailureTag;
    }

    /**
     * Log anomaly: {@code <failure/>} present but {@code task_done} reports success.
     * Should not occur in a well-formed HotSpot log; surfaced for data-quality checks.
     */
    public boolean hasAnomalousFailureSignal() {
        return hasFailureTag && Boolean.TRUE.equals(success);
    }
}
package com.observe.domain.analysis.model.methods;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * One compilation of one method, as recorded by the log: the attributes of its
 * {@code task_queued}, {@code task}, {@code nmethod} and {@code task_done} tags,
 * flattened into scalars. {@code status} is the classification of those facts
 * (queued, compiling, emitted, failed) computed once when the entry is built.
 *
 * <p>Plain report data — built by {@code CompiledMethodsExtractor}, never from
 * a JITWatch type.</p>
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CompilationEntry {

    private String compileId;
    private String compiler;
    private CompilationKind compilationKind;
    private CompilationStatus status;
    private Integer level;
    private Integer osrBci;

    private String failureReason;

    private Integer nativeSize;
    private Long iicount;

    private Double queuedSeconds;
    private Double startSeconds;
    private Double emitSeconds;

    private boolean emitted;
    private boolean finished;
    private boolean failed;
    private Boolean success;

    public boolean isOsr() {
        return compilationKind == CompilationKind.OSR;
    }

    public boolean isC2n() {
        return compilationKind == CompilationKind.C2N;
    }

    public boolean isUnfinished() {
        return !finished;
    }
}

package com.observe.domain.analysis.model;

import com.observe.domain.analysis.model.methods.CompilationKind;
import com.observe.domain.analysis.model.methods.Compiler;
import com.observe.domain.analysis.model.methods.Level;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.util.UUID;

/**
 * One point on the session-wide compilation timeline.
 *
 * <p>The timeline deliberately contains only HotSpot queue and emitted nmethod
 * events. A queue event is retained even when it never produces an nmethod;
 * an nmethod is retained even when no matching queue event exists. Events are
 * never deduplicated and no lifecycle stage is inferred.</p>
 *
 * <p>{@code sequence} is the zero-based position in the chronologically sorted
 * timeline; equal timestamps keep their original JITWatch callback order.
 * {@code timestampSeconds} is the original stamp from the event's lifecycle tag
 * in seconds, keeping its full fractional precision. {@code methodId}
 * references {@link com.observe.domain.analysis.model.methods.CompiledMethodInfo#getMethodId()}
 * and is {@code null} when the member could not be resolved.</p>
 */
@Getter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CompilationTimelineEvent {

    private int sequence;
    private Type type;
    private Double timestampSeconds;
    private UUID methodId;
    private String compileId;
    private Compiler compiler;
    private CompilationKind compilationKind;
    private Level level;

    /**
     * On-stack replacement bytecode index. Only set for OSR compilations whose
     * source event actually carries it; never inferred.
     */
    private Integer osrBci;

    public enum Type {
        QUEUE,
        NMETHOD
    }
}

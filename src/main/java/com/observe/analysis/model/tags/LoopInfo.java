package com.observe.analysis.model.tags;

import com.observe.analysis.model.Record;

import java.io.Serial;
import java.io.Serializable;

/**
 * A C2 loop optimization decision: one {@code <loop_tree>} (outer) or
 * {@code <loop>} (inner) tag. Raw attributes stay in the inherited {@code attrs}.
 */
public class LoopInfo extends Record implements Serializable {
    @Serial
    private static final long serialVersionUID = 1L;
    /**
     * {@code idx} attribute of the loop, or -1 when absent.
     */
    public int idx = -1;
    /**
     * True for a {@code <loop>}, false for a {@code <loop_tree>}.
     */
    public boolean innerLoop;
    /**
     * {@code idx} of the enclosing {@code <loop_tree>}, or null at the top level.
     */
    public Integer parentIdx;
    /**
     * True for a loop the compiler marked as an inner loop of another loop.
     */
    public boolean inner;

    @Override
    public String toString() {
        // <loop_tree> carries no attributes at all; only <loop> has idx/inner_loop.
        return String.format("    LOOP %sidx=%d inner=%s parent=%s attrs=%s",
            innerLoop ? "" : "tree:", idx, inner, parentIdx, attrs);
    }
}

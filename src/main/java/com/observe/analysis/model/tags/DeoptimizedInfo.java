package com.observe.analysis.model.tags;

import com.observe.analysis.model.Record;

import java.io.Serial;
import java.io.Serializable;

public class DeoptimizedInfo extends Record implements Serializable {
    @Serial
    private static final long serialVersionUID = 1L;
    public String thread;
    public String reason;
    public String pc;
    public String compileIdRef;
    public String compiler;
    public int level = -1;
    public String method;

    @Override
    public String toString() {
        return String.format("    DEOPTIMIZED id=%s reason=%s pc=%s", compileIdRef, reason, pc);
    }
}

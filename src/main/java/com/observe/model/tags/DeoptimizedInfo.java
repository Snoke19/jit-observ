package com.observe.model.tags;

import com.observe.model.Record;

public class DeoptimizedInfo extends Record {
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

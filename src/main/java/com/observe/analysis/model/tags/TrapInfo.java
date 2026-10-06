package com.observe.analysis.model.tags;

import com.observe.analysis.model.Record;

import java.io.Serial;
import java.io.Serializable;

import static com.observe.analysis.parser.Attrs.shortName;

public class TrapInfo extends Record implements Serializable {
    @Serial
    private static final long serialVersionUID = 1L;
    /**
     * Full JVM descriptor from a top-level <jvms method='..'> tag.
     */
    public String methodSignature;
    /**
     * RUNTIME (deoptimization while executing) or COMPILE_TIME.
     */
    public String phase;
    public String reason;
    public String action;
    public String kind;
    public Integer bci;
    public String thread;
    public String compileKind;
    public String compiler;
    public int level = -1;
    public long stamp = -1;
    public String debugId;
    public String klassId;
    public String klassName;
    public String method;
    public String comment;

    public boolean isRuntime() {
        return "RUNTIME".equals(phase);
    }

    @Override
    public String toString() {
        return String.format("    TRAP(%s) %s reason=%s action=%s bci=%s",
            phase, shortName(method), reason, action, bci);
    }
}

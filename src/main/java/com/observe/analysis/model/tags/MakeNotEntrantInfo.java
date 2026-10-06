package com.observe.analysis.model.tags;

import com.observe.analysis.model.Record;

import java.io.Serial;
import java.io.Serializable;

public class MakeNotEntrantInfo extends Record implements Serializable {
    @Serial
    private static final long serialVersionUID = 1L;
    public String thread;
    public String compileIdRef;
    public String compiler;
    public int level = -1;
    public long stamp = -1;

    @Override
    public String toString() {
        return String.format("    MAKE_NOT_ENTRANT id=%s thread=%s", compileIdRef, thread);
    }
}

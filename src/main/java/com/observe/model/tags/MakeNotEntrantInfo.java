package com.observe.model.tags;

import com.observe.model.Record;

public class MakeNotEntrantInfo extends Record {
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

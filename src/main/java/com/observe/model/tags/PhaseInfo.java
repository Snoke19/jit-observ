package com.observe.model.tags;

import com.observe.model.Record;

public class PhaseInfo extends Record {
    public String name;
    public long stamp = -1;
    public boolean done;

    @Override
    public String toString() {
        return String.format("    PHASE %s stamp=%d%s", name, stamp, done ? " (done)" : "");
    }
}

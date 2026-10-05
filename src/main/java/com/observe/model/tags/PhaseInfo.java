package com.observe.model.tags;

import com.observe.model.Record;

import java.io.Serial;
import java.io.Serializable;

public class PhaseInfo extends Record implements Serializable {
    @Serial
    private static final long serialVersionUID = 1L;
    public String name;
    public long stamp = -1;
    public boolean done;

    @Override
    public String toString() {
        return String.format("    PHASE %s stamp=%d%s", name, stamp, done ? " (done)" : "");
    }
}

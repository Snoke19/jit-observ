package com.observe.analysis.model.tags;

import com.observe.analysis.model.Record;

import java.io.Serial;
import java.io.Serializable;

public class EliminateAllocationInfo extends Record implements Serializable {
    @Serial
    private static final long serialVersionUID = 1L;
    public String typeId;
    public String typeName;
    public Integer bci;
    public String thread;
    public long stamp = -1;
    public String kind;

    @Override
    public String toString() {
        return String.format("    ELIM_ALLOC %s @%s", typeName, bci);
    }
}

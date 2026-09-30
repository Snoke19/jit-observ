package com.observe.model.tags;

import com.observe.model.Record;

public class EliminateAllocationInfo extends Record {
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

package com.observe.model.tags;

import com.observe.model.Record;

public class IntrinsicInfo extends Record {
    public String intrinsicId;
    public boolean virtualIntrinsic;
    public String nodes;
    public String caller;
    public Integer bci;

    @Override
    public String toString() {
        return String.format("    INTRINSIC %s virtual=%s nodes=%s @%s",
            intrinsicId, virtualIntrinsic, nodes, bci);
    }
}

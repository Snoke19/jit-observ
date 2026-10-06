package com.observe.analysis.model.tags;

import com.observe.analysis.model.Record;

import java.io.Serial;
import java.io.Serializable;

public class IntrinsicInfo extends Record implements Serializable {
    @Serial
    private static final long serialVersionUID = 1L;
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

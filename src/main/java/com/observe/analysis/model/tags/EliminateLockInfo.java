package com.observe.analysis.model.tags;

import com.observe.analysis.model.Record;

import java.io.Serial;
import java.io.Serializable;

public class EliminateLockInfo extends Record implements Serializable {
    @Serial
    private static final long serialVersionUID = 1L;
    public String kind;
    public String objectId;
    public String objectName;
    public Integer bci;

    @Override
    public String toString() {
        return String.format("    ELIM_LOCK %s object=%s @%s", kind, objectName, bci);
    }
}

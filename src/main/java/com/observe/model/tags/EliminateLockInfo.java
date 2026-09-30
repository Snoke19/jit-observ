package com.observe.model.tags;

import com.observe.model.Record;

public class EliminateLockInfo extends Record {
    public String kind;
    public String objectId;
    public String objectName;
    public Integer bci;

    @Override
    public String toString() {
        return String.format("    ELIM_LOCK %s object=%s @%s", kind, objectName, bci);
    }
}

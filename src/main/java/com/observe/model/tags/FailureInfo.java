package com.observe.model.tags;

import com.observe.model.Record;

public class FailureInfo extends Record {
    public String reason;
    public String compileIdRef;

    @Override
    public String toString() {
        return String.format("    FAILURE %s", reason);
    }
}

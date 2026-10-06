package com.observe.analysis.model.tags;

import com.observe.analysis.model.Record;

import java.io.Serial;
import java.io.Serializable;

public class FailureInfo extends Record implements Serializable {
    @Serial
    private static final long serialVersionUID = 1L;
    public String reason;
    public String compileIdRef;

    @Override
    public String toString() {
        return String.format("    FAILURE %s", reason);
    }
}

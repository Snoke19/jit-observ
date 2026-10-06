package com.observe.analysis.model.tags;

import com.observe.analysis.model.Record;

import java.io.Serial;
import java.io.Serializable;

public class CastUpInfo extends Record implements Serializable {
    @Serial
    private static final long serialVersionUID = 1L;
    public String reason;
    public String fromId;
    public String fromName;
    public String toId;
    public String toName;

    @Override
    public String toString() {
        return String.format("    CAST_UP %s from=%s to=%s", reason, fromName, toName);
    }
}

package com.observe.model.tags;

import com.observe.model.Record;

public class CastUpInfo extends Record {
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

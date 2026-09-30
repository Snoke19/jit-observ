package com.observe.model.tags;

import com.observe.model.Record;

import static com.observe.util.Attrs.shortName;

public class AssertNullInfo extends Record {
    public String method;
    public Integer bci;
    public String reason;

    @Override
    public String toString() {
        return String.format("    ASSERT_NULL %s @%s reason=%s", shortName(method), bci, reason);
    }
}

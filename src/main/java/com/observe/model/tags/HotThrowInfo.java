package com.observe.model.tags;

import com.observe.model.Record;

import static com.observe.util.Attrs.shortName;

public class HotThrowInfo extends Record {
    public String method;
    public Integer bci;
    public String compileIdRef;
    public long stamp = -1;
    public String kind;

    @Override
    public String toString() {
        return String.format("    HOT_THROW %s @%s", shortName(method), bci);
    }
}

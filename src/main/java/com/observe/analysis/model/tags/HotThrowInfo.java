package com.observe.analysis.model.tags;

import com.observe.analysis.model.Record;

import java.io.Serial;
import java.io.Serializable;

import static com.observe.analysis.parser.Attrs.shortName;

public class HotThrowInfo extends Record implements Serializable {
    @Serial
    private static final long serialVersionUID = 1L;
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

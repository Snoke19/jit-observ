package com.observe.model.tags;

import com.observe.model.RawTag;
import com.observe.model.Record;

import static com.observe.util.Attrs.shortName;

public class LateInlineInfo extends Record {
    public String callee;
    public Integer bci;
    public long stamp = -1;
    public RawTag nestedTask;

    @Override
    public String toString() {
        return String.format("    LATE_INLINE %s", shortName(callee));
    }
}

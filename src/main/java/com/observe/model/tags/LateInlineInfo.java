package com.observe.model.tags;

import com.observe.model.RawTag;
import com.observe.model.Record;

import java.io.Serial;
import java.io.Serializable;

import static com.observe.util.Attrs.shortName;

public class LateInlineInfo extends Record implements Serializable {
    @Serial
    private static final long serialVersionUID = 1L;
    public String callee;
    public Integer bci;
    public long stamp = -1;
    public RawTag nestedTask;

    @Override
    public String toString() {
        return String.format("    LATE_INLINE %s", shortName(callee));
    }
}

package com.observe.model.tags;

import com.observe.model.Record;

public class BytecodeOpInfo extends Record {
    public Integer bci;
    public int code;
    public String method;

    @Override
    public String toString() {
        return String.format("    BC @%-4s code=%d", bci, code);
    }
}

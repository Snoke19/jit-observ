package com.observe.analysis.model.tags;

import com.observe.analysis.model.Record;

import java.io.Serial;
import java.io.Serializable;

public class BytecodeOpInfo extends Record implements Serializable {
    @Serial
    private static final long serialVersionUID = 1L;
    public Integer bci;
    public int code;
    public String method;

    @Override
    public String toString() {
        return String.format("    BC @%-4s code=%d", bci, code);
    }
}

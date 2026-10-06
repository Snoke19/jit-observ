package com.observe.analysis.model.tags;

import com.observe.analysis.model.Record;

import java.io.Serial;
import java.io.Serializable;

public class ParseInfo extends Record implements Serializable {
    @Serial
    private static final long serialVersionUID = 1L;
    /**
     * id of the method being parsed (top level).
     */
    public String methodId;
    public String methodSignature;
    public double uses;
    public long stamp;
    public String result;
    public String buildIR;
    /**
     * true for the compilation's root parse, false for a nested (inlined) one.
     */
    public boolean root;
}

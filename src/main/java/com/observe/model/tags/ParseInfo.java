package com.observe.model.tags;

import com.observe.model.Record;

public class ParseInfo extends Record {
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

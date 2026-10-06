package com.observe.analysis.model.tags;

import com.observe.analysis.model.Record;

import java.io.Serial;
import java.io.Serializable;

import static com.observe.analysis.parser.Attrs.shortName;

public class PredictedCallInfo extends Record implements Serializable {
    @Serial
    private static final long serialVersionUID = 1L;
    public Integer bci;
    public String klassId;
    public String klassName;
    public String caller;

    @Override
    public String toString() {
        return String.format("    PCALL %s @%s klass=%s", shortName(caller), bci, klassName);
    }
}

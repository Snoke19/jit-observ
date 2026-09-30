package com.observe.model.tags;

import com.observe.model.Record;

import static com.observe.util.Attrs.shortName;

public class PredictedCallInfo extends Record {
    public Integer bci;
    public String klassId;
    public String klassName;
    public String caller;

    @Override
    public String toString() {
        return String.format("    PCALL %s @%s klass=%s", shortName(caller), bci, klassName);
    }
}

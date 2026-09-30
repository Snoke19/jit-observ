package com.observe.model.tags;

import com.observe.model.Record;

public class DependencyInfo extends Record {
    public String type;
    public String ctxkId;
    public String ctxkName;
    public String xId;
    public String xName;

    @Override
    public String toString() {
        return String.format("    DEPENDENCY %s ctxk=%s x=%s", type, ctxkName, xName);
    }
}

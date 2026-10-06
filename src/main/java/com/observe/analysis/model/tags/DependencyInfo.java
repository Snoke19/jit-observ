package com.observe.analysis.model.tags;

import com.observe.analysis.model.Record;

import java.io.Serial;
import java.io.Serializable;

public class DependencyInfo extends Record implements Serializable {
    @Serial
    private static final long serialVersionUID = 1L;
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

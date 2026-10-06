package com.observe.analysis.model.tags;

import com.observe.analysis.model.Record;

import java.io.Serial;
import java.io.Serializable;

public class ObserveInfo extends Record implements Serializable {
    @Serial
    private static final long serialVersionUID = 1L;
    public String that;
    public String method;
    public Integer bci;

    @Override
    public String toString() {
        return String.format("    OBSERVE %s", that);
    }
}

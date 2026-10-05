package com.observe.model.tags;

import com.observe.model.Record;

import java.io.Serial;
import java.io.Serializable;

import static com.observe.util.Attrs.shortName;

public class DirectCallInfo extends Record implements Serializable {
    @Serial
    private static final long serialVersionUID = 1L;
    /**
     * Either direct_call or virtual_call (call-kind markers emitted by C1).
     */
    public String kind;
    public Integer bci;
    public String caller;

    @Override
    public String toString() {
        return String.format("    %s %s @%s", kind, shortName(caller), bci);
    }
}

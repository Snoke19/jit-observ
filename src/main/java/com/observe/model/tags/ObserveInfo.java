package com.observe.model.tags;

import com.observe.model.Record;

public class ObserveInfo extends Record {
    public String that;
    public String method;
    public Integer bci;

    @Override
    public String toString() {
        return String.format("    OBSERVE %s", that);
    }
}

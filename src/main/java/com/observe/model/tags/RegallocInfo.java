package com.observe.model.tags;

import com.observe.model.Record;

public class RegallocInfo extends Record {
    public int attempts = -1;
    public boolean success;

    @Override
    public String toString() {
        return String.format("    REGALLOC attempts=%d success=%s", attempts, success);
    }
}

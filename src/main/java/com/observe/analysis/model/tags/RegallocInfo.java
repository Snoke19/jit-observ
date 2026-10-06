package com.observe.analysis.model.tags;

import com.observe.analysis.model.Record;

import java.io.Serial;
import java.io.Serializable;

public class RegallocInfo extends Record implements Serializable {
    @Serial
    private static final long serialVersionUID = 1L;
    public int attempts = -1;
    public boolean success;

    @Override
    public String toString() {
        return String.format("    REGALLOC attempts=%d success=%s", attempts, success);
    }
}

package com.observe.analysis.model.tags;

import com.observe.analysis.model.Record;

import java.io.Serial;
import java.io.Serializable;

/**
 * A tag that carries nothing but a timestamp (e.g. {@code <parse_done stamp='...'/>}).
 */
public class StampInfo extends Record implements Serializable {
    @Serial
    private static final long serialVersionUID = 1L;
    public String tagName;
    public long stamp = -1;

    @Override
    public String toString() {
        return String.format("    %s stamp=%d", tagName, stamp);
    }
}

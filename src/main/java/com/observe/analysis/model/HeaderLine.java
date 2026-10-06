package com.observe.analysis.model;

import java.io.Serial;
import java.io.Serializable;

/**
 * A single line of the split log, with its original line number.
 */
public class HeaderLine implements Serializable {
    @Serial
    private static final long serialVersionUID = 1L;
    public final long number;
    public final String line;

    public HeaderLine(long number, String line) {
        this.number = number;
        this.line = line;
    }
}

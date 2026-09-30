package com.observe.model;

/**
 * A single line of the split log, with its original line number.
 */
public class HeaderLine {
    public final long number;
    public final String line;

    public HeaderLine(long number, String line) {
        this.number = number;
        this.line = line;
    }
}

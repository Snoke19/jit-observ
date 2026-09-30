package com.observe.command;

import com.observe.parser.LogFormat;

public class Options {

    public String filter;

    /**
     * How many members to expand in detail (0 = all).
     */
    public int limit = 50;

    /**
     * How many JIT events to print under --events (0 = all).
     */
    public int eventLimit = 200;

    public boolean showAssembly;
    public boolean showRaw;

    /**
     * Maximum raw XML depth. Integer.MAX_VALUE means unlimited.
     */
    public int rawDepth = Integer.MAX_VALUE;

    public boolean showEvents;
    public boolean showBytecode = true;
    public boolean showSplitLog = true;

    public LogFormat format;
}

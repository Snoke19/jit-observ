package com.observe.app.cli;

import com.observe.analysis.parser.LogFormat;

import java.io.Serial;
import java.io.Serializable;

public class Options implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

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

    /**
     * Which log dialect to parse.
     *
     * <p>Defaults to HOTSPOT. It used to default to null, which meant every Options
     * built by hand rather than by picocli - {@code new Options()} in ApiServer, say -
     * reached {@link com.observe.analysis.parser.ParserFactory#create} with a null format and
     * threw IllegalArgumentException on the first upload. picocli supplies its own
     * default from the annotation, so this only ever matters to non-CLI callers.
     */
    public LogFormat format = LogFormat.HOTSPOT;
}

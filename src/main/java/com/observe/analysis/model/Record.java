package com.observe.analysis.model;

import java.io.Serial;
import java.io.Serializable;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Common base for all typed records: raw attributes plus bookkeeping fields.
 */
public abstract class Record implements Serializable {
    @Serial
    private static final long serialVersionUID = 1L;
    public String compileId;
    public int depth;
    /**
     * The raw {@code stamp} attribute in seconds (HotSpot writes it as a decimal,
     * e.g. {@code stamp='0.280'}), or -1 when the tag carries no stamp.
     * Additive: the millisecond value from {@code ParseUtil.getStamp} is kept
     * separately on the individual records.
     */
    public double stampSeconds = -1;
    public final Map<String, String> attrs = new LinkedHashMap<>();
}

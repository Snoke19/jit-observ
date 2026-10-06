package com.observe.analysis.model;

import java.io.Serial;
import java.io.Serializable;

public class CodeCacheEntry implements Serializable {
    @Serial
    private static final long serialVersionUID = 1L;
    public String type;
    public long stamp;
    public long nativeCodeSize;
    public long freeCodeCache;
    public long nativeAddress;
    public int compilationLevel;
    public String method;
    public String compileId;
}

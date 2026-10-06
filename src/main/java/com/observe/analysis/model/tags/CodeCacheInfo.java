package com.observe.analysis.model.tags;

import com.observe.analysis.model.Record;

import java.io.Serial;
import java.io.Serializable;

public class CodeCacheInfo extends Record implements Serializable {
    @Serial
    private static final long serialVersionUID = 1L;
    public long totalBlobs = -1;
    public long nmethods = -1;
    public long adapters = -1;
    public long freeCodeCache = -1;

    @Override
    public String toString() {
        return String.format("    CODE_CACHE blobs=%d nmethods=%d adapters=%d free=%d",
            totalBlobs, nmethods, adapters, freeCodeCache);
    }
}

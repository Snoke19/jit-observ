package com.observe.model.tags;

import com.observe.model.Record;

public class CodeCacheInfo extends Record {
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

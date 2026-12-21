package com.observe.domain.analysis.report.codecache;

public record CodeCacheEventInfo(Type type,
                                 double timestampSeconds,
                                 long freeCodeCacheBytes,
                                 long nativeCodeSizeBytes
) {
    public enum Type {
        COMPILATION,
        SWEEPER,
        CACHE_FULL
    }
}
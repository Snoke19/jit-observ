package com.observe.domain.analysis.report.codecache;

public record CodeCacheEventInfo(Type type, double timestampSeconds, long freeCodeCacheBytes) {

    public enum Type {
        COMPILATION,
        SWEEPER,
        CACHE_FULL
    }
}
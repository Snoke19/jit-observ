package com.observe.domain.jitlog;

public record CodeCacheEventInfo(Type type, double timestampMillis, long freeCodeCacheBytes) {

    public enum Type {
        COMPILATION,
        SWEEPER,
        CACHE_FULL
    }
}
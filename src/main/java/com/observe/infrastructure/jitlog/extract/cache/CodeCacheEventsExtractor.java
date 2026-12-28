package com.observe.infrastructure.jitlog.extract.cache;

import com.chrisnewland.jitwatch.model.CodeCacheEvent;
import com.observe.domain.jitlog.extract.cache.CodeCacheEventInfo;

import java.util.Comparator;
import java.util.List;
import java.util.Objects;

public final class CodeCacheEventsExtractor {

    private final List<CodeCacheEvent> codeCacheEvents;

    public CodeCacheEventsExtractor(List<CodeCacheEvent> codeCacheEvents) {
        this.codeCacheEvents = codeCacheEvents;
    }

    private static CodeCacheEventInfo.Type mapType(CodeCacheEvent.CodeCacheEventType eventType) {
        if (eventType == CodeCacheEvent.CodeCacheEventType.COMPILATION) return CodeCacheEventInfo.Type.COMPILATION;
        if (eventType == CodeCacheEvent.CodeCacheEventType.SWEEPER) return CodeCacheEventInfo.Type.SWEEPER;
        if (eventType == CodeCacheEvent.CodeCacheEventType.CACHE_FULL) return CodeCacheEventInfo.Type.CACHE_FULL;
        return null;
    }

    public List<CodeCacheEventInfo> extract() {
        if (codeCacheEvents == null || codeCacheEvents.isEmpty()) return List.of();

        return codeCacheEvents.stream()
            .filter(Objects::nonNull)
            .sorted(Comparator.comparingLong(CodeCacheEvent::getStamp))
            .map(this::toInfo)
            .filter(Objects::nonNull)
            .toList();
    }

    private CodeCacheEventInfo toInfo(CodeCacheEvent event) {
        CodeCacheEventInfo.Type type = mapType(event.getEventType());
        if (type == null) return null;

        return new CodeCacheEventInfo(type, event.getStamp(), event.getFreeCodeCache());
    }
}

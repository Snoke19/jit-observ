package com.observe.domain.jitlog.extract.cache;

import com.chrisnewland.jitwatch.model.CodeCacheEvent;

import java.util.Comparator;
import java.util.List;
import java.util.Objects;

public final class CodeCacheEventsExtractor {

    private final List<CodeCacheEvent> codeCacheEvents;

    public CodeCacheEventsExtractor(List<CodeCacheEvent> codeCacheEvents) {
        this.codeCacheEvents = codeCacheEvents;
    }

    public List<CodeCacheEventInfo> extract() {
        if (codeCacheEvents == null || codeCacheEvents.isEmpty()) return List.of();

        return codeCacheEvents.stream()
            .filter(Objects::nonNull)
            .filter(event -> event.getEventType() != null)
            .sorted(Comparator.comparingLong(CodeCacheEvent::getStamp))
            .map(this::toInfo)
            .toList();
    }

    private CodeCacheEventInfo toInfo(CodeCacheEvent event) {
        return new CodeCacheEventInfo(
            CodeCacheEventInfo.Type.valueOf(event.getEventType().name()),
            event.getStamp(),
            event.getFreeCodeCache()
        );
    }
}

package com.observe.infrastructure.jitlog.extract.cache;

import com.chrisnewland.jitwatch.model.CodeCacheEvent.CodeCacheEventType;
import com.observe.domain.jitlog.CodeCacheEvent;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;

@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class CodeCacheEventsExtractor {

    private static final Map<CodeCacheEventType, CodeCacheEvent.Type> TYPE_MAPPING = Map.of(
        CodeCacheEventType.COMPILATION, CodeCacheEvent.Type.COMPILATION,
        CodeCacheEventType.SWEEPER, CodeCacheEvent.Type.SWEEPER,
        CodeCacheEventType.CACHE_FULL, CodeCacheEvent.Type.CACHE_FULL
    );

    public static List<CodeCacheEvent> extract(List<com.chrisnewland.jitwatch.model.CodeCacheEvent> codeCacheEvents) {
        if (codeCacheEvents.isEmpty()) return List.of();

        return codeCacheEvents.stream()
            .filter(Objects::nonNull)
            .filter(event -> event.getEventType() != null)
            .sorted(Comparator.comparingLong(com.chrisnewland.jitwatch.model.CodeCacheEvent::getStamp))
            .map(CodeCacheEventsExtractor::toInfoOrNull)
            .filter(Objects::nonNull)
            .toList();
    }

    private static CodeCacheEvent toInfoOrNull(com.chrisnewland.jitwatch.model.CodeCacheEvent event) {
        CodeCacheEvent.Type mappedType = TYPE_MAPPING.get(event.getEventType());
        if (mappedType == null) return null;

        return new CodeCacheEvent(
            mappedType,
            event.getStamp(),
            event.getFreeCodeCache()
        );
    }
}

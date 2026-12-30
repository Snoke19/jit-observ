package com.observe.infrastructure.jitlog.extract.cache;

import com.chrisnewland.jitwatch.model.CodeCacheEvent;
import com.chrisnewland.jitwatch.model.CodeCacheEvent.CodeCacheEventType;
import com.observe.domain.jitlog.parser.CodeCacheEventInfo;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;

@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class CodeCacheEventsExtractor {

    private static final Map<CodeCacheEventType, CodeCacheEventInfo.Type> TYPE_MAPPING = Map.of(
        CodeCacheEventType.COMPILATION, CodeCacheEventInfo.Type.COMPILATION,
        CodeCacheEventType.SWEEPER, CodeCacheEventInfo.Type.SWEEPER,
        CodeCacheEventType.CACHE_FULL, CodeCacheEventInfo.Type.CACHE_FULL
    );

    public static List<CodeCacheEventInfo> extract(List<CodeCacheEvent> codeCacheEvents) {
        if (codeCacheEvents.isEmpty()) return List.of();

        return codeCacheEvents.stream()
            .filter(Objects::nonNull)
            .filter(event -> event.getEventType() != null)
            .sorted(Comparator.comparingLong(CodeCacheEvent::getStamp))
            .map(CodeCacheEventsExtractor::toInfoOrNull)
            .filter(Objects::nonNull)
            .toList();
    }

    private static CodeCacheEventInfo toInfoOrNull(CodeCacheEvent event) {
        CodeCacheEventInfo.Type mappedType = TYPE_MAPPING.get(event.getEventType());
        if (mappedType == null) return null;

        return new CodeCacheEventInfo(
            mappedType,
            event.getStamp(),
            event.getFreeCodeCache()
        );
    }
}

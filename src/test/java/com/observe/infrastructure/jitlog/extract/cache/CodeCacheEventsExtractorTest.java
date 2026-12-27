package com.observe.infrastructure.jitlog.extract.cache;

import com.chrisnewland.jitwatch.model.CodeCacheEvent;
import com.chrisnewland.jitwatch.model.CodeCacheEvent.CodeCacheEventType;
import com.observe.domain.jitlog.extract.cache.CodeCacheEventInfo;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class CodeCacheEventsExtractorTest {

    @Test
    void maps_supported_event_types_and_preserves_stamp_order() {
        List<CodeCacheEvent> events = List.of(
            new CodeCacheEvent(CodeCacheEventType.SWEEPER, 2_000L, 0L, 4_096L),
            new CodeCacheEvent(CodeCacheEventType.COMPILATION, 1_000L, 0L, 8_192L),
            new CodeCacheEvent(CodeCacheEventType.CACHE_FULL, 3_000L, 0L, 0L)
        );

        assertThat(new CodeCacheEventsExtractor(events).extract()).containsExactly(
            new CodeCacheEventInfo(CodeCacheEventInfo.Type.COMPILATION, 1_000.0, 8_192L),
            new CodeCacheEventInfo(CodeCacheEventInfo.Type.SWEEPER, 2_000.0, 4_096L),
            new CodeCacheEventInfo(CodeCacheEventInfo.Type.CACHE_FULL, 3_000.0, 0L)
        );
    }

    @Test
    void skips_null_events_null_types_and_unsupported_event_types() {
        CodeCacheEventType unsupportedType = mock(CodeCacheEventType.class);
        when(unsupportedType.ordinal()).thenReturn(99);
        CodeCacheEvent unsupportedEvent = mock(CodeCacheEvent.class);
        when(unsupportedEvent.getEventType()).thenReturn(unsupportedType);
        when(unsupportedEvent.getStamp()).thenReturn(500L);
        when(unsupportedEvent.getFreeCodeCache()).thenReturn(1L);

        List<CodeCacheEvent> events = Arrays.asList(
            null,
            unsupportedEvent,
            new CodeCacheEvent(null, 1_000L, 0L, 2L),
            new CodeCacheEvent(CodeCacheEventType.SWEEPER, 2_000L, 0L, 3L)
        );

        assertThat(new CodeCacheEventsExtractor(events).extract())
            .containsExactly(new CodeCacheEventInfo(CodeCacheEventInfo.Type.SWEEPER, 2_000.0, 3L));
    }

    @Test
    void null_or_empty_input_produces_no_events() {
        assertThat(new CodeCacheEventsExtractor(null).extract()).isEmpty();
        assertThat(new CodeCacheEventsExtractor(List.of()).extract()).isEmpty();
    }
}

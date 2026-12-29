package com.observe.infrastructure.jitlog.extract.cache;

import com.chrisnewland.jitwatch.model.CodeCacheEvent;
import com.chrisnewland.jitwatch.model.CodeCacheEvent.CodeCacheEventType;
import com.observe.domain.jitlog.extract.cache.CodeCacheEventInfo;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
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
        assertThat(new CodeCacheEventsExtractor(List.of()).extract()).isEmpty();
    }

    @Test
    void single_event_with_null_type_produces_no_events() {
        List<CodeCacheEvent> events = List.of(
            new CodeCacheEvent(null, 500L, 0L, 10L)
        );

        assertThat(new CodeCacheEventsExtractor(events).extract()).isEmpty();
    }

    @Test
    void non_empty_list_of_only_nulls_produces_no_events() {
        List<CodeCacheEvent> events = Arrays.asList(null, null, null);

        assertThat(new CodeCacheEventsExtractor(events).extract()).isEmpty();
    }

    @Test
    void sort_is_stable_for_events_with_equal_stamps() {
        CodeCacheEvent first = new CodeCacheEvent(CodeCacheEventType.COMPILATION, 1_000L, 0L, 1L);
        CodeCacheEvent second = new CodeCacheEvent(CodeCacheEventType.SWEEPER, 1_000L, 0L, 2L);
        CodeCacheEvent third = new CodeCacheEvent(CodeCacheEventType.CACHE_FULL, 1_000L, 0L, 3L);

        List<CodeCacheEvent> events = List.of(first, second, third);

        assertThat(new CodeCacheEventsExtractor(events).extract()).containsExactly(
            new CodeCacheEventInfo(CodeCacheEventInfo.Type.COMPILATION, 1_000.0, 1L),
            new CodeCacheEventInfo(CodeCacheEventInfo.Type.SWEEPER, 1_000.0, 2L),
            new CodeCacheEventInfo(CodeCacheEventInfo.Type.CACHE_FULL, 1_000.0, 3L)
        );
    }

    @Test
    void negative_and_zero_stamps_sort_correctly() {
        List<CodeCacheEvent> events = List.of(
            new CodeCacheEvent(CodeCacheEventType.SWEEPER, 0L, 0L, 1L),
            new CodeCacheEvent(CodeCacheEventType.COMPILATION, -500L, 0L, 2L),
            new CodeCacheEvent(CodeCacheEventType.CACHE_FULL, -1L, 0L, 3L)
        );

        assertThat(new CodeCacheEventsExtractor(events).extract()).containsExactly(
            new CodeCacheEventInfo(CodeCacheEventInfo.Type.COMPILATION, -500.0, 2L),
            new CodeCacheEventInfo(CodeCacheEventInfo.Type.CACHE_FULL, -1.0, 3L),
            new CodeCacheEventInfo(CodeCacheEventInfo.Type.SWEEPER, 0.0, 1L)
        );
    }

    @Test
    void very_large_stamp_values_do_not_lose_precision_incorrectly() {
        long largeStamp = 9_007_199_254_740_993L; // 2^53 + 1
        List<CodeCacheEvent> events = List.of(
            new CodeCacheEvent(CodeCacheEventType.COMPILATION, largeStamp, 0L, 1L),
            new CodeCacheEvent(CodeCacheEventType.SWEEPER, largeStamp - 1, 0L, 2L)
        );

        List<CodeCacheEventInfo> result = new CodeCacheEventsExtractor(events).extract();

        assertThat(result).extracting(CodeCacheEventInfo::type)
            .containsExactly(CodeCacheEventInfo.Type.SWEEPER, CodeCacheEventInfo.Type.COMPILATION);
    }

    @Test
    void extract_does_not_mutate_input_list_order() {
        CodeCacheEvent first = new CodeCacheEvent(CodeCacheEventType.CACHE_FULL, 3_000L, 0L, 1L);
        CodeCacheEvent second = new CodeCacheEvent(CodeCacheEventType.COMPILATION, 1_000L, 0L, 2L);
        List<CodeCacheEvent> mutableInput = new ArrayList<>(List.of(first, second));

        new CodeCacheEventsExtractor(mutableInput).extract();

        assertThat(mutableInput).containsExactly(first, second);
    }

    @Test
    void mixed_valid_unsupported_null_type_and_null_element_in_one_list() {
        CodeCacheEventType unsupportedType = mock(CodeCacheEventType.class);
        CodeCacheEvent unsupportedEvent = mock(CodeCacheEvent.class);
        when(unsupportedEvent.getEventType()).thenReturn(unsupportedType);
        when(unsupportedEvent.getStamp()).thenReturn(1_500L);
        when(unsupportedEvent.getFreeCodeCache()).thenReturn(999L);

        List<CodeCacheEvent> events = Arrays.asList(
            new CodeCacheEvent(CodeCacheEventType.CACHE_FULL, 4_000L, 0L, 0L),
            null,
            new CodeCacheEvent(null, 2_500L, 0L, 5L),
            unsupportedEvent,
            new CodeCacheEvent(CodeCacheEventType.COMPILATION, 500L, 0L, 10L),
            new CodeCacheEvent(CodeCacheEventType.SWEEPER, 3_500L, 0L, 20L)
        );

        assertThat(new CodeCacheEventsExtractor(events).extract()).containsExactly(
            new CodeCacheEventInfo(CodeCacheEventInfo.Type.COMPILATION, 500.0, 10L),
            new CodeCacheEventInfo(CodeCacheEventInfo.Type.SWEEPER, 3_500.0, 20L),
            new CodeCacheEventInfo(CodeCacheEventInfo.Type.CACHE_FULL, 4_000.0, 0L)
        );
    }

    @Test
    void unsupported_event_type_is_never_confused_with_a_real_constant_of_ordinal_zero() {
        CodeCacheEventType unsupportedType = mock(CodeCacheEventType.class);
        CodeCacheEvent unsupportedEvent = mock(CodeCacheEvent.class);
        when(unsupportedEvent.getEventType()).thenReturn(unsupportedType);
        when(unsupportedEvent.getStamp()).thenReturn(1_500L);
        when(unsupportedEvent.getFreeCodeCache()).thenReturn(999L);

        List<CodeCacheEvent> events = List.of(unsupportedEvent);

        assertThat(new CodeCacheEventsExtractor(events).extract()).isEmpty();
    }
}

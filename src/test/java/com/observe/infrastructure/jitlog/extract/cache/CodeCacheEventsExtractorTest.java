package com.observe.infrastructure.jitlog.extract.cache;

import com.chrisnewland.jitwatch.model.CodeCacheEvent.CodeCacheEventType;
import com.observe.domain.jitlog.CodeCacheEvent;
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
        List<com.chrisnewland.jitwatch.model.CodeCacheEvent> events = List.of(
            new com.chrisnewland.jitwatch.model.CodeCacheEvent(CodeCacheEventType.SWEEPER, 2_000L, 0L, 4_096L),
            new com.chrisnewland.jitwatch.model.CodeCacheEvent(CodeCacheEventType.COMPILATION, 1_000L, 0L, 8_192L),
            new com.chrisnewland.jitwatch.model.CodeCacheEvent(CodeCacheEventType.CACHE_FULL, 3_000L, 0L, 0L)
        );

        assertThat(CodeCacheEventsExtractor.extract(events)).containsExactly(
            new CodeCacheEvent(CodeCacheEvent.Type.COMPILATION, 1_000.0, 8_192L),
            new CodeCacheEvent(CodeCacheEvent.Type.SWEEPER, 2_000.0, 4_096L),
            new CodeCacheEvent(CodeCacheEvent.Type.CACHE_FULL, 3_000.0, 0L)
        );
    }

    @Test
    void skips_null_events_null_types_and_unsupported_event_types() {
        CodeCacheEventType unsupportedType = mock(CodeCacheEventType.class);
        when(unsupportedType.ordinal()).thenReturn(99);
        com.chrisnewland.jitwatch.model.CodeCacheEvent unsupportedEvent = mock(com.chrisnewland.jitwatch.model.CodeCacheEvent.class);
        when(unsupportedEvent.getEventType()).thenReturn(unsupportedType);
        when(unsupportedEvent.getStamp()).thenReturn(500L);
        when(unsupportedEvent.getFreeCodeCache()).thenReturn(1L);

        List<com.chrisnewland.jitwatch.model.CodeCacheEvent> events = Arrays.asList(
            null,
            unsupportedEvent,
            new com.chrisnewland.jitwatch.model.CodeCacheEvent(null, 1_000L, 0L, 2L),
            new com.chrisnewland.jitwatch.model.CodeCacheEvent(CodeCacheEventType.SWEEPER, 2_000L, 0L, 3L)
        );

        assertThat(CodeCacheEventsExtractor.extract(events))
            .containsExactly(new CodeCacheEvent(CodeCacheEvent.Type.SWEEPER, 2_000.0, 3L));
    }

    @Test
    void null_or_empty_input_produces_no_events() {
        assertThat(CodeCacheEventsExtractor.extract(List.of())).isEmpty();
    }

    @Test
    void single_event_with_null_type_produces_no_events() {
        List<com.chrisnewland.jitwatch.model.CodeCacheEvent> events = List.of(
            new com.chrisnewland.jitwatch.model.CodeCacheEvent(null, 500L, 0L, 10L)
        );

        assertThat(CodeCacheEventsExtractor.extract(events)).isEmpty();
    }

    @Test
    void non_empty_list_of_only_nulls_produces_no_events() {
        List<com.chrisnewland.jitwatch.model.CodeCacheEvent> events = Arrays.asList(null, null, null);

        assertThat(CodeCacheEventsExtractor.extract(events)).isEmpty();
    }

    @Test
    void sort_is_stable_for_events_with_equal_stamps() {
        com.chrisnewland.jitwatch.model.CodeCacheEvent first = new com.chrisnewland.jitwatch.model.CodeCacheEvent(CodeCacheEventType.COMPILATION, 1_000L, 0L, 1L);
        com.chrisnewland.jitwatch.model.CodeCacheEvent second = new com.chrisnewland.jitwatch.model.CodeCacheEvent(CodeCacheEventType.SWEEPER, 1_000L, 0L, 2L);
        com.chrisnewland.jitwatch.model.CodeCacheEvent third = new com.chrisnewland.jitwatch.model.CodeCacheEvent(CodeCacheEventType.CACHE_FULL, 1_000L, 0L, 3L);

        List<com.chrisnewland.jitwatch.model.CodeCacheEvent> events = List.of(first, second, third);

        assertThat(CodeCacheEventsExtractor.extract(events)).containsExactly(
            new CodeCacheEvent(CodeCacheEvent.Type.COMPILATION, 1_000.0, 1L),
            new CodeCacheEvent(CodeCacheEvent.Type.SWEEPER, 1_000.0, 2L),
            new CodeCacheEvent(CodeCacheEvent.Type.CACHE_FULL, 1_000.0, 3L)
        );
    }

    @Test
    void negative_and_zero_stamps_sort_correctly() {
        List<com.chrisnewland.jitwatch.model.CodeCacheEvent> events = List.of(
            new com.chrisnewland.jitwatch.model.CodeCacheEvent(CodeCacheEventType.SWEEPER, 0L, 0L, 1L),
            new com.chrisnewland.jitwatch.model.CodeCacheEvent(CodeCacheEventType.COMPILATION, -500L, 0L, 2L),
            new com.chrisnewland.jitwatch.model.CodeCacheEvent(CodeCacheEventType.CACHE_FULL, -1L, 0L, 3L)
        );

        assertThat(CodeCacheEventsExtractor.extract(events)).containsExactly(
            new CodeCacheEvent(CodeCacheEvent.Type.COMPILATION, -500.0, 2L),
            new CodeCacheEvent(CodeCacheEvent.Type.CACHE_FULL, -1.0, 3L),
            new CodeCacheEvent(CodeCacheEvent.Type.SWEEPER, 0.0, 1L)
        );
    }

    @Test
    void very_large_stamp_values_do_not_lose_precision_incorrectly() {
        long largeStamp = 9_007_199_254_740_993L; // 2^53 + 1
        List<com.chrisnewland.jitwatch.model.CodeCacheEvent> events = List.of(
            new com.chrisnewland.jitwatch.model.CodeCacheEvent(CodeCacheEventType.COMPILATION, largeStamp, 0L, 1L),
            new com.chrisnewland.jitwatch.model.CodeCacheEvent(CodeCacheEventType.SWEEPER, largeStamp - 1, 0L, 2L)
        );

        List<CodeCacheEvent> result = CodeCacheEventsExtractor.extract(events);

        assertThat(result).extracting(CodeCacheEvent::type)
            .containsExactly(CodeCacheEvent.Type.SWEEPER, CodeCacheEvent.Type.COMPILATION);
    }

    @Test
    void extract_does_not_mutate_input_list_order() {
        com.chrisnewland.jitwatch.model.CodeCacheEvent first = new com.chrisnewland.jitwatch.model.CodeCacheEvent(CodeCacheEventType.CACHE_FULL, 3_000L, 0L, 1L);
        com.chrisnewland.jitwatch.model.CodeCacheEvent second = new com.chrisnewland.jitwatch.model.CodeCacheEvent(CodeCacheEventType.COMPILATION, 1_000L, 0L, 2L);
        List<com.chrisnewland.jitwatch.model.CodeCacheEvent> mutableInput = new ArrayList<>(List.of(first, second));

        CodeCacheEventsExtractor.extract(mutableInput);

        assertThat(mutableInput).containsExactly(first, second);
    }

    @Test
    void mixed_valid_unsupported_null_type_and_null_element_in_one_list() {
        CodeCacheEventType unsupportedType = mock(CodeCacheEventType.class);
        com.chrisnewland.jitwatch.model.CodeCacheEvent unsupportedEvent = mock(com.chrisnewland.jitwatch.model.CodeCacheEvent.class);
        when(unsupportedEvent.getEventType()).thenReturn(unsupportedType);
        when(unsupportedEvent.getStamp()).thenReturn(1_500L);
        when(unsupportedEvent.getFreeCodeCache()).thenReturn(999L);

        List<com.chrisnewland.jitwatch.model.CodeCacheEvent> events = Arrays.asList(
            new com.chrisnewland.jitwatch.model.CodeCacheEvent(CodeCacheEventType.CACHE_FULL, 4_000L, 0L, 0L),
            null,
            new com.chrisnewland.jitwatch.model.CodeCacheEvent(null, 2_500L, 0L, 5L),
            unsupportedEvent,
            new com.chrisnewland.jitwatch.model.CodeCacheEvent(CodeCacheEventType.COMPILATION, 500L, 0L, 10L),
            new com.chrisnewland.jitwatch.model.CodeCacheEvent(CodeCacheEventType.SWEEPER, 3_500L, 0L, 20L)
        );

        assertThat(CodeCacheEventsExtractor.extract(events)).containsExactly(
            new CodeCacheEvent(CodeCacheEvent.Type.COMPILATION, 500.0, 10L),
            new CodeCacheEvent(CodeCacheEvent.Type.SWEEPER, 3_500.0, 20L),
            new CodeCacheEvent(CodeCacheEvent.Type.CACHE_FULL, 4_000.0, 0L)
        );
    }

    @Test
    void unsupported_event_type_is_never_confused_with_a_real_constant_of_ordinal_zero() {
        CodeCacheEventType unsupportedType = mock(CodeCacheEventType.class);
        com.chrisnewland.jitwatch.model.CodeCacheEvent unsupportedEvent = mock(com.chrisnewland.jitwatch.model.CodeCacheEvent.class);
        when(unsupportedEvent.getEventType()).thenReturn(unsupportedType);
        when(unsupportedEvent.getStamp()).thenReturn(1_500L);
        when(unsupportedEvent.getFreeCodeCache()).thenReturn(999L);

        List<com.chrisnewland.jitwatch.model.CodeCacheEvent> events = List.of(unsupportedEvent);

        assertThat(CodeCacheEventsExtractor.extract(events)).isEmpty();
    }
}

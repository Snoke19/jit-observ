package com.observe.infrastructure.jitlog.extract.compilation_timeline;

import com.chrisnewland.jitwatch.model.*;
import com.observe.domain.compiled_methods.model.CompiledMethodInfo;
import com.observe.domain.compiled_methods.model.CompiledMethodsInfo;
import com.observe.domain.compiled_methods.model.Compiler;
import com.observe.domain.compiled_methods.model.Level;
import com.observe.domain.jitlog.extract.compilation_timeline.CompilationTimelineEvent;
import com.observe.infrastructure.jitlog.extract.TimelineEventTypes;
import com.observe.infrastructure.jitlog.parser.execution.JitWatchEventCollector;
import com.observe.infrastructure.jitlog.parser.execution.JitWatchEventSnapshot;
import org.junit.jupiter.api.Test;

import java.util.*;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

class CompilationTimelineExtractorTest {

    private static final String CLASS_NAME = "example.Sample";
    private static final String MEMBER_NAME = "work";
    private static final String RETURN_TYPE = "int";
    private static final String[] PARAMS = {"int"};

    private static List<CompilationTimelineEvent> extract(List<JITEvent> events, CompiledMethodsInfo methods) {
        return extract(events, Map.of(), methods);
    }

    private static List<CompilationTimelineEvent> extract(List<JITEvent> events,
                                                          Map<JITEvent, Tag> tags,
                                                          CompiledMethodsInfo methods) {
        JitWatchEventCollector collector = new JitWatchEventCollector();
        if (events != null) {
            for (JITEvent event : events) {
                if (event == null) {
                    collector.handleJITEvent(null);
                    continue;
                }

                Tag tag = tags == null ? null : tags.get(event);
                CompilationTimelineEvent.Type expectedType = TimelineEventTypes.from(event.getEventType());
                if (tag != null && expectedType != null) {
                    collector.captureTag(tag, expectedType, event.getEventMember());
                }
                collector.handleJITEvent(event);
            }
        }
        return new CompilationTimelineExtractor(collector.snapshot(), methods).extract();
    }

    private static JITEvent event(long stampMillis, EventType type, IMetaMember member) {
        return new JITEvent(stampMillis, type, member);
    }

    private static Tag tag(String name, String attributes) {
        return new Tag(name, attributes, true);
    }

    private static IMetaMember member() {
        MetaClass metaClass = mock(MetaClass.class);
        when(metaClass.getFullyQualifiedName()).thenReturn(CompilationTimelineExtractorTest.CLASS_NAME);

        IMetaMember member = mock(IMetaMember.class);
        when(member.getMetaClass()).thenReturn(metaClass);
        when(member.getMemberName()).thenReturn(CompilationTimelineExtractorTest.MEMBER_NAME);
        when(member.getReturnTypeName()).thenReturn(CompilationTimelineExtractorTest.RETURN_TYPE);
        when(member.getParamTypeNames()).thenReturn(CompilationTimelineExtractorTest.PARAMS);
        return member;
    }

    private static CompiledMethodInfo method(UUID methodId) {
        return CompiledMethodInfo.builder()
            .methodId(methodId)
            .classSignature(CLASS_NAME)
            .memberName(MEMBER_NAME)
            .returnTypeName(RETURN_TYPE)
            .paramTypeNames(PARAMS)
            .build();
    }

    private static CompiledMethodsInfo methods(CompiledMethodInfo... methods) {
        return CompiledMethodsInfo.of(List.of(methods));
    }

    private static CompiledMethodsInfo defaultMethods(UUID methodId) {
        return methods(method(methodId));
    }

    @Test
    void queue_and_nmethod_use_their_own_tags_and_are_sorted_by_event_timestamp() {
        UUID methodId = UUID.randomUUID();
        IMetaMember member = member();
        JITEvent queue = event(1_000, EventType.QUEUE, member);
        JITEvent nmethod = event(2_500, EventType.NMETHOD_C1, member);
        Map<JITEvent, Tag> tags = new IdentityHashMap<>();
        tags.put(queue, tag("task_queued", "compile_id='7' compiler='c1' compile_kind='osr' level='3'"));
        tags.put(nmethod, tag("nmethod", "compile_id='8' compiler='c2' compile_kind='c2n' level='4'"));

        List<CompilationTimelineEvent> timeline = extract(
            List.of(nmethod, queue), tags, defaultMethods(methodId));

        assertThat(timeline).hasSize(2);
        CompilationTimelineEvent queueEvent = timeline.get(0);
        assertThat(queueEvent.getType()).isEqualTo(CompilationTimelineEvent.Type.QUEUE);
        assertThat(queueEvent.getTimestampMillis()).isEqualTo(1_000.0);
        assertThat(queueEvent.getCompileId()).isEqualTo("7");
        assertThat(queueEvent.getCompiler()).isEqualTo(Compiler.C1);
        assertThat(queueEvent.getCompilationKind()).isEqualTo(com.observe.domain.compiled_methods.model.CompilationKind.OSR);
        assertThat(queueEvent.getLevel()).isEqualTo(com.observe.domain.compiled_methods.model.Level.LEVEL_3);
        assertThat(queueEvent.getMethod().getMethodId()).isEqualTo(methodId);
        assertThat(queueEvent.getMethod().getSignature()).isEqualTo(CLASS_NAME);
        assertThat(queueEvent.getMethod().getReturnTypeName()).isEqualTo(RETURN_TYPE);
        assertThat(queueEvent.getMethod().getParamTypeNames()).containsExactly(PARAMS);

        CompilationTimelineEvent nmethodEvent = timeline.get(1);
        assertThat(nmethodEvent.getType()).isEqualTo(CompilationTimelineEvent.Type.NMETHOD);
        assertThat(nmethodEvent.getTimestampMillis()).isEqualTo(2_500.0);
        assertThat(nmethodEvent.getCompileId()).isEqualTo("8");
        assertThat(nmethodEvent.getCompiler()).isEqualTo(Compiler.C2);
        assertThat(nmethodEvent.getCompilationKind()).isEqualTo(com.observe.domain.compiled_methods.model.CompilationKind.C2N);
        assertThat(nmethodEvent.getLevel()).isEqualTo(com.observe.domain.compiled_methods.model.Level.LEVEL_4);
    }

    @Test
    void every_supported_nmethod_event_type_maps_to_nmethod() {
        for (EventType type : List.of(
            EventType.NMETHOD_C1,
            EventType.NMETHOD_C2,
            EventType.NMETHOD_C2N,
            EventType.NMETHOD_J9,
            EventType.NMETHOD_ZING,
            EventType.NMETHOD_FALCON,
            EventType.NMETHOD_JVMCI)) {
            List<CompilationTimelineEvent> timeline = extract(List.of(event(1_000, type, member())), null);

            assertThat(timeline).hasSize(1);
            assertThat(timeline.get(0).getType()).isEqualTo(CompilationTimelineEvent.Type.NMETHOD);
        }
    }

    @Test
    void missing_tag_still_emits_a_basic_event_with_null_metadata() {
        UUID methodId = UUID.randomUUID();
        IMetaMember member = member();

        List<CompilationTimelineEvent> timeline = extract(
            List.of(event(1_234, EventType.QUEUE, member)), null,
            defaultMethods(methodId)
        );

        assertThat(timeline).hasSize(1);
        CompilationTimelineEvent event = timeline.get(0);
        assertThat(event.getType()).isEqualTo(CompilationTimelineEvent.Type.QUEUE);
        assertThat(event.getTimestampMillis()).isEqualTo(1_234.0);
        assertThat(event.getCompileId()).isNull();
        assertThat(event.getCompiler()).isNull();
        assertThat(event.getCompilationKind()).isNull();
        assertThat(event.getLevel()).isNull();
        assertThat(event.getMethod()).isNotNull();
        assertThat(event.getMethod().getMethodId()).isEqualTo(methodId);
    }

    @Test
    void same_timestamp_events_keep_callback_order_and_exact_tag_metadata() {
        IMetaMember member = member();
        JITEvent first = event(1_000, EventType.QUEUE, member);
        JITEvent second = event(1_000, EventType.QUEUE, member);
        Map<JITEvent, Tag> tags = new IdentityHashMap<>();
        tags.put(first, tag("task_queued", "compile_id='1' level='3'"));
        tags.put(second, tag("task_queued", "compile_id='2' level='4'"));

        List<CompilationTimelineEvent> timeline = extract(List.of(first, second), tags, null);

        assertThat(timeline).extracting(CompilationTimelineEvent::getCompileId).containsExactly("1", "2");
        assertThat(timeline).extracting(CompilationTimelineEvent::getLevel).containsExactly(Level.LEVEL_3, Level.LEVEL_4);
        assertThat(timeline).extracting(CompilationTimelineEvent::getTimestampMillis).containsExactly(1_000.0, 1_000.0);
    }

    @Test
    void equal_event_stamps_without_explicit_stamp_attribute_keep_original_list_order() {
        IMetaMember member = member();
        JITEvent first = event(1_000, EventType.QUEUE, member);
        JITEvent second = event(1_000, EventType.QUEUE, member);
        Map<JITEvent, Tag> tags = new IdentityHashMap<>();
        tags.put(first, tag("task_queued", "compile_id='1'"));
        tags.put(second, tag("task_queued", "compile_id='2'"));

        List<CompilationTimelineEvent> timeline = extract(List.of(first, second), tags, null);

        assertThat(timeline).extracting(CompilationTimelineEvent::getCompileId).containsExactly("1", "2");
        assertThat(timeline).extracting(CompilationTimelineEvent::getTimestampMillis).containsExactly(1_000.0, 1_000.0);
    }

    @Test
    void different_parameter_types_do_not_resolve_to_the_report_method() {
        CompiledMethodInfo reportMethod = CompiledMethodInfo.builder()
            .methodId(UUID.randomUUID())
            .classSignature(CLASS_NAME)
            .memberName(MEMBER_NAME)
            .returnTypeName(RETURN_TYPE)
            .paramTypeNames(new String[]{"long"})
            .build();

        List<CompilationTimelineEvent> timeline = extract(
            List.of(event(1_000, EventType.QUEUE, member())),
            methods(reportMethod)
        );

        assertThat(timeline.get(0).getMethod()).isNull();
    }

    @Test
    void report_method_without_a_class_signature_never_matches() {
        CompiledMethodInfo reportMethod = CompiledMethodInfo.builder()
            .methodId(UUID.randomUUID())
            .memberName(MEMBER_NAME)
            .returnTypeName(RETURN_TYPE)
            .paramTypeNames(PARAMS)
            .build();

        List<CompilationTimelineEvent> timeline = extract(
            List.of(event(1_000, EventType.QUEUE, member())), methods(reportMethod));

        assertThat(timeline.get(0).getMethod()).isNull();
    }

    @Test
    void compiled_methods_info_with_no_methods_resolves_to_null() {
        List<CompilationTimelineEvent> timeline = extract(
            List.of(event(1_000, EventType.QUEUE, member())),
            methods()
        );

        assertThat(timeline).hasSize(1);
        assertThat(timeline.get(0).getMethod()).isNull();
    }

    @Test
    void duplicate_method_signatures_resolve_to_the_first_registered_method() {
        UUID firstId = UUID.randomUUID();
        UUID secondId = UUID.randomUUID();

        List<CompilationTimelineEvent> timeline = extract(
            List.of(event(1_000, EventType.QUEUE, member())),
            methods(method(firstId), method(secondId))
        );

        assertThat(timeline.get(0).getMethod().getMethodId()).isEqualTo(firstId);
    }

    @Test
    void unresolved_member_throwing_during_lookup_does_not_propagate_and_emits_null_method() {
        UUID methodId = UUID.randomUUID();
        IMetaMember flaky = mock(IMetaMember.class);
        when(flaky.getMetaClass()).thenThrow(new RuntimeException("member not yet resolved"));

        List<CompilationTimelineEvent> timeline = extract(List.of(event(1_000, EventType.QUEUE, flaky)), defaultMethods(methodId));

        assertThat(timeline).hasSize(1);
        assertThat(timeline.get(0).getMethod()).isNull();
    }

    @Test
    void method_resolution_is_cached_per_member_instance_across_multiple_calls() {
        UUID methodId = UUID.randomUUID();
        IMetaMember member = member();
        MethodReferenceResolver resolver = new MethodReferenceResolver(defaultMethods(methodId));

        CompilationTimelineEvent.MethodRef first = resolver.resolve(member);
        CompilationTimelineEvent.MethodRef second = resolver.resolve(member);

        assertThat(first.getMethodId()).isEqualTo(methodId);
        assertThat(second.getMethodId()).isEqualTo(methodId);
        verify(member, atMostOnce()).getMetaClass();
        verify(member, atMostOnce()).getMemberName();
        verify(member, atMostOnce()).getReturnTypeName();
        verify(member, atMostOnce()).getParamTypeNames();
    }

    @Test
    void tag_with_unrelated_attributes_still_yields_null_metadata() {
        IMetaMember member = member();
        JITEvent queue = event(1_000, EventType.QUEUE, member);
        Map<JITEvent, Tag> tags = new IdentityHashMap<>();
        tags.put(queue, tag("task_queued", "some_other_attr='x'"));

        List<CompilationTimelineEvent> timeline = extract(List.of(queue), tags, null);

        assertThat(timeline).hasSize(1);
        CompilationTimelineEvent result = timeline.get(0);
        assertThat(result.getCompileId()).isNull();
        assertThat(result.getCompiler()).isNull();
        assertThat(result.getCompilationKind()).isNull();
        assertThat(result.getLevel()).isNull();
        assertThat(result.getTimestampMillis()).isEqualTo(1_000.0);
    }

    @Test
    void null_events_mixed_with_real_events_are_filtered_without_breaking_order_or_index_tie_breaks() {
        IMetaMember member = member();
        JITEvent first = event(1_000, EventType.QUEUE, member);
        JITEvent second = event(1_000, EventType.QUEUE, member);
        Map<JITEvent, Tag> tags = new IdentityHashMap<>();
        tags.put(first, tag("task_queued", "compile_id='1'"));
        tags.put(second, tag("task_queued", "compile_id='2'"));

        List<CompilationTimelineEvent> timeline = extract(Arrays.asList(null, first, null, second, null), tags, null);

        assertThat(timeline).extracting(CompilationTimelineEvent::getCompileId).containsExactly("1", "2");
    }

    @Test
    void null_jit_events_never_reach_captured_tag_lookup() {
        JITEvent real = event(1_000, EventType.QUEUE, member());
        JitWatchEventSnapshot snapshot = mock(JitWatchEventSnapshot.class);
        when(snapshot.jitEvents()).thenReturn(java.util.Arrays.asList(null, real, null));

        List<CompilationTimelineEvent> timeline = new CompilationTimelineExtractor(snapshot, null).extract();

        assertThat(timeline).hasSize(1);
        verify(snapshot, never()).capturedTagFor(null);
        verify(snapshot).capturedTagFor(real);
    }

    @Test
    void all_null_jit_events_produce_an_empty_timeline_without_any_captured_tag_lookup() {
        JitWatchEventSnapshot snapshot = mock(JitWatchEventSnapshot.class);
        when(snapshot.jitEvents()).thenReturn(java.util.Arrays.asList(null, null, null));

        List<CompilationTimelineEvent> timeline = new CompilationTimelineExtractor(snapshot, null).extract();

        assertThat(timeline).isEmpty();
        verify(snapshot, never()).capturedTagFor(any());
    }

    @Test
    void null_member_events_are_retained_without_method_or_metadata() {
        List<CompilationTimelineEvent> timeline = extract(
            List.of(event(1_000, EventType.NMETHOD_C2, null)),
            null
        );

        assertThat(timeline).hasSize(1);
        assertThat(timeline.get(0).getMethod()).isNull();
        assertThat(timeline.get(0).getCompileId()).isNull();
    }

    @Test
    void task_null_and_unsupported_events_are_ignored() {
        IMetaMember member = member();

        assertThat(extract(java.util.Arrays.asList(
            event(1_000, EventType.TASK, member),
            event(1_000, null, member),
            null), null)).isEmpty();
    }

    @Test
    void empty_events_produce_an_empty_timeline() {
        assertThat(extract(List.of(), null)).isEmpty();
        assertThat(extract(null, null)).isEmpty();
    }

    @Test
    void constructor_rejects_null_snapshot() {
        assertThatThrownBy(() -> new CompilationTimelineExtractor(null, null)).isInstanceOf(NullPointerException.class);
    }

    @Test
    void snapshot_returning_null_jit_events_produces_an_empty_timeline_without_further_lookups() {
        JitWatchEventSnapshot snapshot = mock(JitWatchEventSnapshot.class);
        when(snapshot.jitEvents()).thenReturn(null);

        List<CompilationTimelineEvent> timeline = new CompilationTimelineExtractor(snapshot, null).extract();

        assertThat(timeline).isEmpty();
        verify(snapshot).jitEvents();
        verifyNoMoreInteractions(snapshot);
    }

    @Test
    void snapshot_returning_an_empty_jit_events_list_produces_an_empty_timeline_without_further_lookups() {
        JitWatchEventSnapshot snapshot = mock(JitWatchEventSnapshot.class);
        when(snapshot.jitEvents()).thenReturn(List.of());

        List<CompilationTimelineEvent> timeline = new CompilationTimelineExtractor(snapshot, null).extract();

        assertThat(timeline).isEmpty();
        verify(snapshot).jitEvents();
        verifyNoMoreInteractions(snapshot);
    }

    @Test
    void methods_report_is_never_consulted_when_there_are_no_jit_events() {
        JitWatchEventSnapshot snapshot = mock(JitWatchEventSnapshot.class);
        when(snapshot.jitEvents()).thenReturn(null);
        CompiledMethodsInfo methods = mock(CompiledMethodsInfo.class);

        List<CompilationTimelineEvent> timeline = new CompilationTimelineExtractor(snapshot, methods).extract();

        assertThat(timeline).isEmpty();
        verifyNoInteractions(methods);
    }

    @Test
    void empty_timeline_result_is_immutable() {
        JitWatchEventSnapshot snapshot = mock(JitWatchEventSnapshot.class);
        when(snapshot.jitEvents()).thenReturn(List.of());

        List<CompilationTimelineEvent> timeline = new CompilationTimelineExtractor(snapshot, null).extract();

        assertThatThrownBy(() -> timeline.add(null))
            .isInstanceOf(UnsupportedOperationException.class);
    }

    @Test
    void stamp_completed_is_preferred_over_stamp() {
        IMetaMember member = member();
        JITEvent event = event(1_000, EventType.NMETHOD_C2, member);
        Map<JITEvent, Tag> tags = new IdentityHashMap<>();
        tags.put(event, tag("nmethod", "stamp='1.000000' stamp_completed='2.000250' compile_id='8'"));

        List<CompilationTimelineEvent> timeline = extract(List.of(event), tags, null);

        assertThat(timeline).hasSize(1);
        assertThat(timeline.get(0).getTimestampMillis())
            .isCloseTo(2_000.25, org.assertj.core.data.Offset.offset(0.001));
    }

    @Test
    void falls_back_to_event_stamp_when_tag_has_no_stamp_attribute() {
        IMetaMember member = member();
        JITEvent event = event(1_234, EventType.QUEUE, member);
        Map<JITEvent, Tag> tags = new IdentityHashMap<>();
        tags.put(event, tag("task_queued", "compile_id='7' level='3'"));

        List<CompilationTimelineEvent> timeline = extract(List.of(event), tags, null);

        assertThat(timeline).hasSize(1);
        assertThat(timeline.get(0).getTimestampMillis()).isEqualTo(1_234.0);
    }

    @Test
    void falls_back_to_event_stamp_when_no_tag_is_captured() {
        IMetaMember member = member();
        JITEvent event = event(5_678, EventType.NMETHOD_C1, member);

        List<CompilationTimelineEvent> timeline = extract(List.of(event), null, null);

        assertThat(timeline).hasSize(1);
        assertThat(timeline.get(0).getTimestampMillis()).isEqualTo(5_678.0);
    }

    @Test
    void events_with_same_millisecond_but_different_sub_millisecond_timestamps_keep_distinct_values() {
        IMetaMember member = member();
        JITEvent first = event(1_000, EventType.QUEUE, member);
        JITEvent second = event(1_000, EventType.QUEUE, member);
        Map<JITEvent, Tag> tags = new IdentityHashMap<>();
        tags.put(first, tag("task_queued", "stamp='1.000100' compile_id='1'"));
        tags.put(second, tag("task_queued", "stamp='1.000900' compile_id='2'"));

        List<CompilationTimelineEvent> timeline = extract(List.of(first, second), tags, null);

        assertThat(timeline).hasSize(2);
        assertThat(timeline.get(0).getTimestampMillis()).isCloseTo(1_000.1, org.assertj.core.data.Offset.offset(0.001));
        assertThat(timeline.get(0).getCompileId()).isEqualTo("1");
        assertThat(timeline.get(1).getTimestampMillis()).isCloseTo(1_000.9, org.assertj.core.data.Offset.offset(0.001));
        assertThat(timeline.get(1).getCompileId()).isEqualTo("2");
    }

    @Test
    void events_are_sorted_by_precise_timestamp_not_millisecond_stamp() {
        IMetaMember member = member();
        JITEvent eventA = event(1_000, EventType.QUEUE, member);
        JITEvent eventB = event(1_000, EventType.QUEUE, member);
        Map<JITEvent, Tag> tags = new IdentityHashMap<>();
        tags.put(eventA, tag("task_queued", "stamp='1.000900' compile_id='A'"));
        tags.put(eventB, tag("task_queued", "stamp='1.000100' compile_id='B'"));

        List<CompilationTimelineEvent> timeline = extract(List.of(eventA, eventB), tags, null);

        assertThat(timeline).hasSize(2);
        assertThat(timeline.get(0).getCompileId()).isEqualTo("B");
        assertThat(timeline.get(0).getTimestampMillis()).isCloseTo(1_000.1, org.assertj.core.data.Offset.offset(0.001));
        assertThat(timeline.get(1).getCompileId()).isEqualTo("A");
        assertThat(timeline.get(1).getTimestampMillis()).isCloseTo(1_000.9, org.assertj.core.data.Offset.offset(0.001));
    }

    @Test
    void unparseable_stamp_falls_back_to_event_stamp() {
        IMetaMember member = member();
        JITEvent event = event(2_000, EventType.QUEUE, member);
        Map<JITEvent, Tag> tags = new IdentityHashMap<>();
        tags.put(event, tag("task_queued", "stamp='not-a-number' compile_id='7'"));

        List<CompilationTimelineEvent> timeline = extract(List.of(event), tags, null);

        assertThat(timeline).hasSize(1);
        assertThat(timeline.get(0).getTimestampMillis()).isEqualTo(2_000.0);
    }

    @Test
    void malformed_stamp_completed_falls_back_to_event_stamp_not_tag_stamp() {
        IMetaMember member = member();
        JITEvent event = event(3_000, EventType.NMETHOD_C2, member);

        Map<JITEvent, Tag> tags = new IdentityHashMap<>();
        tags.put(event, tag("nmethod", "stamp='5.000' stamp_completed='bad' compile_id='8'"));

        List<CompilationTimelineEvent> timeline = extract(List.of(event), tags, null);

        assertThat(timeline).hasSize(1);
        assertThat(timeline.get(0).getTimestampMillis()).isEqualTo(3_000.0);
    }
}

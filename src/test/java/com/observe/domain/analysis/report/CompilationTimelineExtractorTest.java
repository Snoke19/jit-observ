package com.observe.domain.analysis.report;

import com.chrisnewland.jitwatch.model.*;
import com.chrisnewland.jitwatch.util.ParseUtil;
import com.observe.domain.analysis.model.CompilationTimelineEvent;
import com.observe.domain.analysis.model.methods.*;
import com.observe.domain.analysis.model.methods.Compiler;
import com.observe.domain.analysis.report.timeline.CompilationTimelineExtractor;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class CompilationTimelineExtractorTest {

    private static final String CLASS_NAME = "example.Sample";
    private static final String MEMBER_NAME = "work";
    private static final String RETURN_TYPE = "int";
    private static final String[] PARAMS = {"int"};

    private static IMetaMember member(Compilation... compilations) {
        MetaClass metaClass = mock(MetaClass.class);
        when(metaClass.getFullyQualifiedName()).thenReturn(CompilationTimelineExtractorTest.CLASS_NAME);

        IMetaMember member = mock(IMetaMember.class);
        when(member.getMetaClass()).thenReturn(metaClass);
        when(member.getMemberName()).thenReturn(CompilationTimelineExtractorTest.MEMBER_NAME);
        when(member.getReturnTypeName()).thenReturn(CompilationTimelineExtractorTest.RETURN_TYPE);
        when(member.getParamTypeNames()).thenReturn(CompilationTimelineExtractorTest.PARAMS);
        when(member.getCompilations()).thenReturn(List.of());

        when(member.getCompilations()).thenReturn(Arrays.asList(compilations));
        return member;
    }

    private static Compilation compilation(int index, String queuedAttributes, String nmethodAttributes) {
        Compilation compilation = new Compilation(null, index);

        if (queuedAttributes != null) {
            compilation.setTagTaskQueued(new Tag("task_queued", queuedAttributes, true));
        }
        if (nmethodAttributes != null) {
            compilation.setTagNMethod(new Tag("nmethod", nmethodAttributes, true));
        }

        return compilation;
    }

    /**
     * Builds the event stamp exactly as JITWatch does (which truncates the
     * fractional part of the second), so the extractor is exercised with the
     * same stamps a real parse produces.
     */
    private static JITEvent event(String stampSeconds, EventType type, IMetaMember member) {
        return new JITEvent(ParseUtil.parseStamp(stampSeconds), type, member);
    }

    private static CompiledMethodInfo method(UUID methodId) {
        return CompiledMethodInfo.builder()
            .methodId(methodId)
            .classSignature(CompilationTimelineExtractorTest.CLASS_NAME)
            .memberName(CompilationTimelineExtractorTest.MEMBER_NAME)
            .returnTypeName(CompilationTimelineExtractorTest.RETURN_TYPE)
            .paramTypeNames(CompilationTimelineExtractorTest.PARAMS)
            .build();
    }

    private static CompiledMethodsInfo methods(CompiledMethodInfo... methods) {
        return CompiledMethodsInfo.of(List.of(methods));
    }

    private static CompiledMethodsInfo defaultMethods(UUID methodId) {
        return methods(method(methodId));
    }

    @Test
    void extracts_queue_then_nmethod_in_timestamp_order() {
        UUID methodId = UUID.randomUUID();
        Compilation compilation = compilation(
            0,
            "stamp='1.000' compile_id='7' compiler='c1' compile_kind='osr' level='3'",
            "stamp='2.500' compile_id='7' compiler='c1' compile_kind='osr' level='3'"
        );
        IMetaMember member = member(compilation);

        List<CompilationTimelineEvent> timeline = CompilationTimelineExtractor.extract(
            List.of(
                event("2.500", EventType.NMETHOD_C1, member),
                event("1.000", EventType.QUEUE, member)
            ),
            defaultMethods(methodId)
        );

        assertThat(timeline).hasSize(2);

        CompilationTimelineEvent queue = timeline.get(0);
        assertThat(queue.getType()).isEqualTo(CompilationTimelineEvent.Type.QUEUE);
        assertThat(queue.getTimestampSeconds()).isEqualTo(1.0);
        assertThat(queue.getMethod()).isNotNull();
        assertThat(queue.getMethod().getMethodId()).isEqualTo(methodId);
        assertThat(queue.getMethod().getName()).isEqualTo(MEMBER_NAME);
        assertThat(queue.getCompiler()).isEqualTo(Compiler.C1);
        assertThat(queue.getCompilationKind()).isEqualTo(CompilationKind.OSR);
        assertThat(queue.getLevel()).isEqualTo(Level.LEVEL_3);

        CompilationTimelineEvent nmethod = timeline.get(1);
        assertThat(nmethod.getType()).isEqualTo(CompilationTimelineEvent.Type.NMETHOD);
        assertThat(nmethod.getTimestampSeconds()).isEqualTo(2.5);
        assertThat(nmethod.getMethod()).isSameAs(queue.getMethod());
        assertThat(nmethod.getCompiler()).isEqualTo(Compiler.C1);
        assertThat(nmethod.getCompilationKind()).isEqualTo(CompilationKind.OSR);
        assertThat(nmethod.getLevel()).isEqualTo(Level.LEVEL_3);
    }

    @Test
    void retains_a_queue_event_that_never_emits_an_nmethod() {
        Compilation compilation = compilation(
            0,
            "stamp='1.500' compile_id='11' compiler='c1' compile_kind='osr' level='3'",
            null
        );
        IMetaMember member = member(compilation);

        List<CompilationTimelineEvent> timeline = CompilationTimelineExtractor.extract(
            List.of(event("1.500", EventType.QUEUE, member)),
            null
        );

        assertThat(timeline.get(0).getMethod()).isNull();

        assertThat(timeline).hasSize(1);
        CompilationTimelineEvent queue = timeline.get(0);
        assertThat(queue.getType()).isEqualTo(CompilationTimelineEvent.Type.QUEUE);
    }

    @Test
    void retains_an_nmethod_without_a_queue() {
        Compilation compilation = compilation(
            0,
            null,
            "stamp='3.000' compile_id='23' compiler='c2' level='4'"
        );
        IMetaMember member = member(compilation);

        List<CompilationTimelineEvent> timeline = CompilationTimelineExtractor.extract(
            List.of(event("3.000", EventType.NMETHOD_C2, member)),
            null
        );

        assertThat(timeline).hasSize(1);
        CompilationTimelineEvent nmethod = timeline.get(0);
        assertThat(nmethod.getType()).isEqualTo(CompilationTimelineEvent.Type.NMETHOD);
        assertThat(nmethod.getCompiler()).isEqualTo(Compiler.C2);
        assertThat(nmethod.getLevel()).isEqualTo(Level.LEVEL_4);
    }

    @Test
    void preserves_multiple_compilations_and_c1_to_c2_recompilation() {
        Compilation c1 = compilation(
            0,
            "stamp='1.000' compile_id='1' compiler='c1' level='3'",
            "stamp='1.100' compile_id='1' compiler='c1' level='3'"
        );
        Compilation c2 = compilation(
            1,
            "stamp='2.000' compile_id='2' compiler='c2' level='4'",
            "stamp='2.100' compile_id='2' compiler='c2' level='4'"
        );
        IMetaMember member = member(c1, c2);

        List<CompilationTimelineEvent> timeline = CompilationTimelineExtractor.extract(
            List.of(
                event("1.000", EventType.QUEUE, member),
                event("1.100", EventType.NMETHOD_C1, member),
                event("2.000", EventType.QUEUE, member),
                event("2.100", EventType.NMETHOD_C2, member)
            ),
            null
        );

        assertThat(timeline).hasSize(4);
        assertThat(timeline).extracting(CompilationTimelineEvent::getType)
            .containsExactly(
                CompilationTimelineEvent.Type.QUEUE,
                CompilationTimelineEvent.Type.NMETHOD,
                CompilationTimelineEvent.Type.QUEUE,
                CompilationTimelineEvent.Type.NMETHOD
            );

        assertThat(timeline.get(0).getCompiler()).isEqualTo(Compiler.C1);
        assertThat(timeline.get(0).getLevel()).isEqualTo(Level.LEVEL_3);
        assertThat(timeline.get(2).getCompiler()).isEqualTo(Compiler.C2);
        assertThat(timeline.get(2).getLevel()).isEqualTo(Level.LEVEL_4);
    }

    @Test
    void keeps_the_callback_order_when_timestamps_are_equal() {
        IMetaMember first = member(compilation(
            0, "stamp='1.000' compile_id='1' compiler='c1' level='3'", null
        ));
        IMetaMember second = member(compilation(
            0, "stamp='1.000' compile_id='2' compiler='c1' level='3'", null
        ));

        List<CompilationTimelineEvent> timeline = CompilationTimelineExtractor.extract(
            List.of(
                event("1.000", EventType.QUEUE, second),
                event("1.000", EventType.QUEUE, first)
            ),
            null
        );

        assertThat(timeline).extracting(CompilationTimelineEvent::getCompiler)
            .containsExactly(Compiler.C1, Compiler.C1);
        assertThat(timeline).extracting(CompilationTimelineEvent::getTimestampSeconds)
            .containsExactly(1.0, 1.0);
    }

    @Test
    void missing_optional_metadata_stays_null_instead_of_being_invented() {
        Compilation compilation = compilation(
            0,
            "stamp='1.000'",
            null
        );
        IMetaMember member = member(compilation);

        List<CompilationTimelineEvent> timeline = CompilationTimelineExtractor.extract(
            List.of(event("1.000", EventType.QUEUE, member)),
            null
        );

        assertThat(timeline).hasSize(1);
        CompilationTimelineEvent event = timeline.get(0);
        assertThat(event.getMethod()).isNull();
        assertThat(event.getCompiler()).isNull();
        assertThat(event.getCompilationKind()).isNull();
        assertThat(event.getLevel()).isNull();
    }

    @Test
    void each_event_reads_compiler_level_and_kind_from_its_own_stage_only() {
        Compilation compilation = compilation(
            0,
            "stamp='1.000' compile_id='1' compiler='c1' compile_kind='osr' level='3'",
            "stamp='1.100' compile_id='1' compiler='c2' compile_kind='c2n' level='4'"
        );
        IMetaMember member = member(compilation);

        List<CompilationTimelineEvent> timeline = CompilationTimelineExtractor.extract(
            List.of(
                event("1.000", EventType.QUEUE, member),
                event("1.100", EventType.NMETHOD_C2, member)
            ),
            null
        );

        assertThat(timeline.get(0).getCompiler()).isEqualTo(Compiler.C1);
        assertThat(timeline.get(0).getCompilationKind()).isEqualTo(CompilationKind.OSR);
        assertThat(timeline.get(0).getLevel()).isEqualTo(Level.LEVEL_3);
        assertThat(timeline.get(1).getCompiler()).isEqualTo(Compiler.C2);
        assertThat(timeline.get(1).getCompilationKind()).isEqualTo(CompilationKind.C2N);
        assertThat(timeline.get(1).getLevel()).isEqualTo(Level.LEVEL_4);
    }

    @Test
    void queue_event_reads_only_the_queued_stage() {
        // Real task_queued tags carry no compiler/compile_kind; nothing is
        // inherited from the later nmethod stage.
        Compilation compilation = compilation(
            0,
            "stamp='1.000' compile_id='1' level='3'",
            "stamp='1.100' compile_id='1' compiler='c2' compile_kind='osr' level='4'"
        );
        IMetaMember member = member(compilation);

        List<CompilationTimelineEvent> timeline = CompilationTimelineExtractor.extract(
            List.of(
                event("1.000", EventType.QUEUE, member),
                event("1.100", EventType.NMETHOD_C2, member)
            ),
            null
        );

        assertThat(timeline.get(0).getCompiler()).isNull();
        assertThat(timeline.get(0).getCompilationKind()).isNull();
        assertThat(timeline.get(0).getLevel()).isEqualTo(Level.LEVEL_3);
        assertThat(timeline.get(1).getCompiler()).isEqualTo(Compiler.C2);
        assertThat(timeline.get(1).getCompilationKind()).isEqualTo(CompilationKind.OSR);
        assertThat(timeline.get(1).getLevel()).isEqualTo(Level.LEVEL_4);
    }

    @Test
    void nmethod_without_a_level_stays_null_even_for_a_c2_compilation() {
        Compilation compilation = compilation(
            0,
            "stamp='1.000' compile_id='1' level='3'",
            "stamp='1.100' compile_id='1' compiler='c2'"
        );
        IMetaMember member = member(compilation);

        List<CompilationTimelineEvent> timeline = CompilationTimelineExtractor.extract(
            List.of(event("1.100", EventType.NMETHOD_C2, member)),
            null
        );

        assertThat(timeline.get(0).getCompiler()).isEqualTo(Compiler.C2);
        assertThat(timeline.get(0).getLevel()).isNull();
    }

    @Test
    void the_task_stage_never_contributes_to_a_timeline_event() {
        Compilation compilation = new Compilation(null, 0);
        compilation.setTagTaskQueued(new Tag("task_queued", "stamp='1.000' compile_id='1'", true));
        compilation.setTagTask(new Task("stamp='1.050' compile_id='1' compiler='c1' compile_kind='osr' level='2'", false));
        compilation.setTagNMethod(new Tag("nmethod", "stamp='1.100' compile_id='1' compiler='c2' level='4'", true));
        IMetaMember member = member(compilation);

        List<CompilationTimelineEvent> timeline = CompilationTimelineExtractor.extract(
            List.of(
                event("1.000", EventType.QUEUE, member),
                event("1.100", EventType.NMETHOD_C2, member)
            ),
            null
        );

        assertThat(timeline.get(0).getCompiler()).isNull();
        assertThat(timeline.get(0).getCompilationKind()).isNull();
        assertThat(timeline.get(0).getLevel()).isNull();
        assertThat(timeline.get(1).getCompiler()).isEqualTo(Compiler.C2);
        assertThat(timeline.get(1).getCompilationKind()).isNull();
        assertThat(timeline.get(1).getLevel()).isEqualTo(Level.LEVEL_4);
    }

    @Test
    void includes_native_wrapper_emission_as_an_nmethod_event() {
        Compilation compilation = compilation(
            0,
            "stamp='1.000' compile_id='9' level='3'",
            "stamp='1.400' compile_id='9' compile_kind='c2n'"
        );
        IMetaMember member = member(compilation);

        List<CompilationTimelineEvent> timeline = CompilationTimelineExtractor.extract(
            List.of(
                event("1.000", EventType.QUEUE, member),
                event("1.400", EventType.NMETHOD_C2N, member)
            ),
            null
        );

        assertThat(timeline).hasSize(2);
        CompilationTimelineEvent wrapper = timeline.get(1);
        assertThat(wrapper.getType()).isEqualTo(CompilationTimelineEvent.Type.NMETHOD);
        assertThat(wrapper.getTimestampSeconds()).isEqualTo(1.4);
        assertThat(wrapper.getCompiler()).isNull();
        assertThat(wrapper.getCompilationKind()).isEqualTo(CompilationKind.C2N);
    }

    @Test
    void c2n_compilation_emitted_with_a_compiler_keeps_its_metadata() {
        Compilation compilation = compilation(
            0,
            "stamp='2.000' compile_id='31' level='4'",
            "stamp='2.500' compile_id='31' compiler='c2' compile_kind='c2n' level='4'"
        );
        IMetaMember member = member(compilation);

        List<CompilationTimelineEvent> timeline = CompilationTimelineExtractor.extract(
            List.of(event("2.500", EventType.NMETHOD_C2, member)),
            null
        );

        assertThat(timeline).hasSize(1);
        CompilationTimelineEvent wrapper = timeline.get(0);
        assertThat(wrapper.getType()).isEqualTo(CompilationTimelineEvent.Type.NMETHOD);
        assertThat(wrapper.getTimestampSeconds()).isEqualTo(2.5);
        assertThat(wrapper.getCompiler()).isEqualTo(Compiler.C2);
        assertThat(wrapper.getCompilationKind()).isEqualTo(CompilationKind.C2N);
        assertThat(wrapper.getLevel()).isEqualTo(Level.LEVEL_4);
    }

    @Test
    void ignores_task_null_and_unsupported_events() {
        IMetaMember member = member(compilation(
            0,
            "stamp='1.000' compile_id='1' compiler='c1' level='3'",
            "stamp='2.000' compile_id='2' compile_kind='c2n'"
        ));

        List<JITEvent> events = new ArrayList<>();
        events.add(event("1.000", EventType.TASK, member));
        events.add(event("3.000", null, member));
        events.add(null);

        List<CompilationTimelineEvent> timeline = CompilationTimelineExtractor.extract(events, null);

        assertThat(timeline).isEmpty();
    }

    @Test
    void empty_events_produce_an_empty_timeline() {
        assertThat(CompilationTimelineExtractor.extract(List.of(), null)).isEmpty();
        assertThat(CompilationTimelineExtractor.extract(null, null)).isEmpty();
    }
}

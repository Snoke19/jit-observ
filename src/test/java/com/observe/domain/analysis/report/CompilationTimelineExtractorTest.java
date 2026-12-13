package com.observe.domain.analysis.report;

import com.chrisnewland.jitwatch.model.*;
import com.chrisnewland.jitwatch.util.ParseUtil;
import com.observe.domain.analysis.model.CompilationTimelineEvent;
import com.observe.domain.analysis.model.methods.*;
import com.observe.domain.analysis.model.methods.Compiler;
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

    private static IMetaMember member(String className, String memberName, String returnType, String... params) {
        MetaClass metaClass = mock(MetaClass.class);
        when(metaClass.getFullyQualifiedName()).thenReturn(className);

        IMetaMember member = mock(IMetaMember.class);
        when(member.getMetaClass()).thenReturn(metaClass);
        when(member.getMemberName()).thenReturn(memberName);
        when(member.getReturnTypeName()).thenReturn(returnType);
        when(member.getParamTypeNames()).thenReturn(params);
        when(member.getCompilations()).thenReturn(List.of());
        return member;
    }

    private static IMetaMember member(Compilation... compilations) {
        IMetaMember member = member(CLASS_NAME, MEMBER_NAME, RETURN_TYPE, PARAMS);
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

    private static CompiledMethodInfo method(
        UUID methodId,
        String className,
        String memberName,
        String returnType,
        String... params
    ) {
        return CompiledMethodInfo.builder()
            .methodId(methodId)
            .classSignature(className)
            .memberName(memberName)
            .returnTypeName(returnType)
            .paramTypeNames(params)
            .build();
    }

    private static CompiledMethodsInfo methods(CompiledMethodInfo... methods) {
        return CompiledMethodsInfo.of(List.of(methods));
    }

    private static CompiledMethodsInfo defaultMethods(UUID methodId) {
        return methods(method(methodId, CLASS_NAME, MEMBER_NAME, RETURN_TYPE, PARAMS));
    }

    @Test
    void extracts_queue_then_nmethod_and_reuses_the_existing_method_id() {
        UUID methodId = UUID.randomUUID();
        Compilation compilation = compilation(
            0,
            "stamp='1.000' compile_id='7' compiler='c1' compile_kind='osr' level='3' osr_bci='42'",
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
        assertThat(queue.getSequence()).isZero();
        assertThat(queue.getType()).isEqualTo(CompilationTimelineEvent.Type.QUEUE);
        assertThat(queue.getTimestampSeconds()).isEqualTo(1.0);
        assertThat(queue.getMethodId()).isEqualTo(methodId);
        assertThat(queue.getCompileId()).isEqualTo("7");
        assertThat(queue.getCompiler()).isEqualTo(Compiler.C1);
        assertThat(queue.getCompilationKind()).isEqualTo(CompilationKind.OSR);
        assertThat(queue.getLevel()).isEqualTo(Level.LEVEL_3);
        assertThat(queue.getOsrBci()).isEqualTo(42);

        CompilationTimelineEvent nmethod = timeline.get(1);
        assertThat(nmethod.getSequence()).isEqualTo(1);
        assertThat(nmethod.getType()).isEqualTo(CompilationTimelineEvent.Type.NMETHOD);
        assertThat(nmethod.getTimestampSeconds()).isEqualTo(2.5);
        assertThat(nmethod.getMethodId()).isEqualTo(methodId);
        assertThat(nmethod.getCompileId()).isEqualTo("7");
        assertThat(nmethod.getCompiler()).isEqualTo(Compiler.C1);
        assertThat(nmethod.getCompilationKind()).isEqualTo(CompilationKind.OSR);
        assertThat(nmethod.getLevel()).isEqualTo(Level.LEVEL_3);
        assertThat(nmethod.getOsrBci()).isEqualTo(42);
    }

    @Test
    void retains_a_queue_event_that_never_emits_an_nmethod() {
        Compilation compilation = compilation(
            0,
            "stamp='1.500' compile_id='11' compiler='c1' compile_kind='osr' level='3' osr_bci='12'",
            null
        );
        IMetaMember member = member(compilation);
        UUID methodId = UUID.randomUUID();
        CompiledMethodInfo known = method(methodId, CLASS_NAME, MEMBER_NAME, RETURN_TYPE, PARAMS);

        List<CompilationTimelineEvent> timeline = CompilationTimelineExtractor.extract(
            List.of(event("1.500", EventType.QUEUE, member)),
            methods(known)
        );

        assertThat(timeline).hasSize(1);
        CompilationTimelineEvent queue = timeline.get(0);
        assertThat(queue.getType()).isEqualTo(CompilationTimelineEvent.Type.QUEUE);
        assertThat(queue.getCompileId()).isEqualTo("11");
        assertThat(queue.getMethodId()).isEqualTo(known.getMethodId());
        assertThat(queue.getOsrBci()).isEqualTo(12);
    }

    @Test
    void retains_an_nmethod_without_a_queue_and_reads_its_compile_id() {
        Compilation compilation = compilation(
            0,
            null,
            "stamp='3.000' compile_id='23' compiler='c2' level='4'"
        );
        IMetaMember member = member(compilation);
        UUID methodId = UUID.randomUUID();

        List<CompilationTimelineEvent> timeline = CompilationTimelineExtractor.extract(
            List.of(event("3.000", EventType.NMETHOD_C2, member)),
            defaultMethods(methodId)
        );

        assertThat(timeline).hasSize(1);
        CompilationTimelineEvent nmethod = timeline.get(0);
        assertThat(nmethod.getType()).isEqualTo(CompilationTimelineEvent.Type.NMETHOD);
        assertThat(nmethod.getCompileId()).isEqualTo("23");
        assertThat(nmethod.getMethodId()).isEqualTo(methodId);
        assertThat(nmethod.getCompiler()).isEqualTo(Compiler.C2);
        assertThat(nmethod.getLevel()).isEqualTo(Level.LEVEL_4);
        assertThat(nmethod.getOsrBci()).isNull();
    }

    @Test
    void preserves_multiple_compilations_and_c1_to_c2_recompilation() {
        UUID methodId = UUID.randomUUID();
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
            defaultMethods(methodId)
        );

        assertThat(timeline).hasSize(4);
        assertThat(timeline).extracting(CompilationTimelineEvent::getSequence)
            .containsExactly(0, 1, 2, 3);
        assertThat(timeline).extracting(CompilationTimelineEvent::getType)
            .containsExactly(
                CompilationTimelineEvent.Type.QUEUE,
                CompilationTimelineEvent.Type.NMETHOD,
                CompilationTimelineEvent.Type.QUEUE,
                CompilationTimelineEvent.Type.NMETHOD
            );
        assertThat(timeline).extracting(CompilationTimelineEvent::getCompileId)
            .containsExactly("1", "1", "2", "2");
        assertThat(timeline).extracting(CompilationTimelineEvent::getMethodId)
            .containsOnly(methodId);

        assertThat(timeline.get(0).getCompiler()).isEqualTo(Compiler.C1);
        assertThat(timeline.get(0).getLevel()).isEqualTo(Level.LEVEL_3);
        assertThat(timeline.get(2).getCompiler()).isEqualTo(Compiler.C2);
        assertThat(timeline.get(2).getLevel()).isEqualTo(Level.LEVEL_4);
    }

    @Test
    void osr_nmethod_without_a_queue_reports_the_kind_but_no_fabricated_bci() {
        Compilation compilation = compilation(
            0,
            null,
            "stamp='4.000' compile_id='31' compiler='c1' compile_kind='osr' level='3'"
        );
        IMetaMember member = member(compilation);

        List<CompilationTimelineEvent> timeline = CompilationTimelineExtractor.extract(
            List.of(event("4.000", EventType.NMETHOD_C1, member)),
            defaultMethods(UUID.randomUUID())
        );

        assertThat(timeline).hasSize(1);
        assertThat(timeline.get(0).getCompilationKind()).isEqualTo(CompilationKind.OSR);
        assertThat(timeline.get(0).getOsrBci()).isNull();
    }

    @Test
    void never_reports_a_bci_for_a_compilation_that_is_not_osr() {
        Compilation compilation = compilation(
            0,
            "stamp='1.000' compile_id='5' compiler='c2' level='4' osr_bci='12'",
            null
        );
        IMetaMember member = member(compilation);

        List<CompilationTimelineEvent> timeline = CompilationTimelineExtractor.extract(
            List.of(event("1.000", EventType.QUEUE, member)),
            defaultMethods(UUID.randomUUID())
        );

        assertThat(timeline).hasSize(1);
        assertThat(timeline.get(0).getCompilationKind()).isNull();
        assertThat(timeline.get(0).getOsrBci()).isNull();
    }

    @Test
    void keeps_the_callback_order_when_timestamps_are_equal() {
        UUID firstId = UUID.randomUUID();
        UUID secondId = UUID.randomUUID();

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
            methods(
                method(firstId, CLASS_NAME, MEMBER_NAME, RETURN_TYPE, PARAMS),
                method(secondId, CLASS_NAME, MEMBER_NAME, RETURN_TYPE, PARAMS)
            )
        );

        assertThat(timeline).extracting(CompilationTimelineEvent::getSequence)
            .containsExactly(0, 1);
        assertThat(timeline).extracting(CompilationTimelineEvent::getCompileId)
            .containsExactly("2", "1");
        assertThat(timeline).extracting(CompilationTimelineEvent::getTimestampSeconds)
            .containsExactly(1.0, 1.0);
    }

    @Test
    void keeps_an_event_of_an_unresolved_method_with_a_null_method_id() {
        Compilation compilation = compilation(
            0,
            "stamp='1.000' compile_id='9' compiler='c1' level='3'",
            null
        );
        IMetaMember unknown = member("example.Unknown", "missing", "void");
        when(unknown.getCompilations()).thenReturn(List.of(compilation));

        List<CompilationTimelineEvent> timeline = CompilationTimelineExtractor.extract(
            List.of(event("1.000", EventType.QUEUE, unknown)),
            defaultMethods(UUID.randomUUID())
        );

        assertThat(timeline).hasSize(1);
        assertThat(timeline.get(0).getMethodId()).isNull();
        assertThat(timeline.get(0).getCompileId()).isEqualTo("9");
        assertThat(timeline.get(0).getCompiler()).isEqualTo(Compiler.C1);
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
            defaultMethods(UUID.randomUUID())
        );

        assertThat(timeline).hasSize(1);
        CompilationTimelineEvent event = timeline.get(0);
        assertThat(event.getCompileId()).isNull();
        assertThat(event.getCompiler()).isNull();
        assertThat(event.getCompilationKind()).isNull();
        assertThat(event.getLevel()).isNull();
        assertThat(event.getOsrBci()).isNull();
    }

    @Test
    void queue_metadata_does_not_copy_the_later_nmethod_stage() {
        Compilation compilation = compilation(
            0,
            "stamp='1.000' compile_id='1' compiler='c1' level='3'",
            "stamp='1.100' compile_id='1' compiler='c2' level='4'"
        );
        IMetaMember member = member(compilation);

        List<CompilationTimelineEvent> timeline = CompilationTimelineExtractor.extract(
            List.of(
                event("1.000", EventType.QUEUE, member),
                event("1.100", EventType.NMETHOD_C2, member)
            ),
            defaultMethods(UUID.randomUUID())
        );

        assertThat(timeline.get(0).getCompiler()).isEqualTo(Compiler.C1);
        assertThat(timeline.get(0).getLevel()).isEqualTo(Level.LEVEL_3);
        assertThat(timeline.get(1).getCompiler()).isEqualTo(Compiler.C2);
        assertThat(timeline.get(1).getLevel()).isEqualTo(Level.LEVEL_4);
    }

    @Test
    void resolves_overloads_by_their_parameter_types() {
        UUID intId = UUID.randomUUID();
        UUID stringId = UUID.randomUUID();

        IMetaMember intMember = member(compilation(
            0, "stamp='1.000' compile_id='1' compiler='c1' level='3'", null
        ));
        IMetaMember stringMember = member(compilation(
            0, "stamp='2.000' compile_id='2' compiler='c1' level='3'", null
        ));
        when(stringMember.getParamTypeNames()).thenReturn(new String[]{"java.lang.String"});

        List<CompilationTimelineEvent> timeline = CompilationTimelineExtractor.extract(
            List.of(
                event("2.000", EventType.QUEUE, stringMember),
                event("1.000", EventType.QUEUE, intMember)
            ),
            methods(
                method(intId, CLASS_NAME, MEMBER_NAME, RETURN_TYPE, "int"),
                method(stringId, CLASS_NAME, MEMBER_NAME, RETURN_TYPE, "java.lang.String")
            )
        );

        assertThat(timeline).extracting(CompilationTimelineEvent::getMethodId)
            .containsExactly(intId, stringId);
    }

    @Test
    void ignores_task_c2n_null_and_unsupported_events() {
        IMetaMember member = member(compilation(
            0,
            "stamp='1.000' compile_id='1' compiler='c1' level='3'",
            "stamp='2.000' compile_id='2' compile_kind='c2n'"
        ));

        List<JITEvent> events = new ArrayList<>();
        events.add(event("1.000", EventType.TASK, member));
        events.add(event("2.000", EventType.NMETHOD_C2N, member));
        events.add(event("3.000", null, member));
        events.add(null);

        List<CompilationTimelineEvent> timeline = CompilationTimelineExtractor.extract(
            events,
            new CompiledMethodsInfo()
        );

        assertThat(timeline).isEmpty();
    }

    @Test
    void empty_events_produce_an_empty_timeline() {
        assertThat(CompilationTimelineExtractor.extract(List.of(), null)).isEmpty();
        assertThat(CompilationTimelineExtractor.extract(null, null)).isEmpty();
    }
}

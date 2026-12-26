package com.observe.domain.analysis.report;

import com.chrisnewland.jitwatch.model.*;
import com.observe.domain.compiled_methods.model.*;
import com.observe.domain.compiled_methods.model.Compiler;
import com.observe.domain.jitlog.extract.compilation_timeline.CompilationTimelineEvent;
import com.observe.domain.jitlog.extract.compilation_timeline.CompilationTimelineExtractor;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class CompilationTimelineExtractorTest {

    /**
     * JITWatch stores whole milliseconds. Parse with a fixed decimal format
     * so these fixtures do not depend on the machine's default locale.
     */
    private static JITEvent event(String stampMillis, EventType type, IMetaMember member) {
        return new JITEvent((long) (Double.parseDouble(stampMillis) * 1000), type, member);
    }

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

    @Test
    void ambiguous_millisecond_stamps_do_not_borrow_compilation_metadata() {
        Compilation first = compilation(0, "stamp='1.0001' compile_id='1' level='3'", null);
        Compilation second = compilation(1, "stamp='1.0009' compile_id='2' level='4'", null);
        IMetaMember member = member(second, first);

        List<CompilationTimelineEvent> timeline = CompilationTimelineExtractor.extract(List.of(
            event("1.0001", EventType.QUEUE, member), event("1.0009", EventType.QUEUE, member)), null);

        assertThat(timeline).hasSize(2);
        assertThat(timeline).extracting(CompilationTimelineEvent::getCompileId).containsExactly(null, null);
        assertThat(timeline).extracting(CompilationTimelineEvent::getLevel).containsExactly(null, null);
        assertThat(timeline).extracting(CompilationTimelineEvent::getTimestampMillis).containsExactly(1000.0, 1000.0);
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
        assertThat(queue.getTimestampMillis()).isEqualTo(1000.0);
        assertThat(queue.getCompileId()).isEqualTo("7");
        assertThat(compilation.getCompileID()).isEqualTo("7");
        assertThat(queue.getMethod()).isNotNull();
        assertThat(queue.getMethod().getMethodId()).isEqualTo(methodId);
        assertThat(queue.getMethod().getMethodName()).isEqualTo(MEMBER_NAME);
        assertThat(queue.getMethod().getSignature()).isEqualTo(CLASS_NAME);
        assertThat(queue.getMethod().getReturnTypeName()).isEqualTo(RETURN_TYPE);
        assertThat(queue.getMethod().getParamTypeNames()).containsExactly(PARAMS);
        assertThat(queue.getCompiler()).isEqualTo(Compiler.C1);
        assertThat(queue.getCompilationKind()).isEqualTo(CompilationKind.OSR);
        assertThat(queue.getLevel()).isEqualTo(Level.LEVEL_3);

        CompilationTimelineEvent nmethod = timeline.get(1);
        assertThat(nmethod.getType()).isEqualTo(CompilationTimelineEvent.Type.NMETHOD);
        assertThat(nmethod.getTimestampMillis()).isEqualTo(2500.0);
        assertThat(nmethod.getCompileId()).isEqualTo("7");
        assertThat(nmethod.getMethod()).isSameAs(queue.getMethod());
        assertThat(nmethod.getCompiler()).isEqualTo(Compiler.C1);
        assertThat(nmethod.getCompilationKind()).isEqualTo(CompilationKind.OSR);
        assertThat(nmethod.getLevel()).isEqualTo(Level.LEVEL_3);
    }

    @Test
    void a_report_method_without_a_class_signature_never_matches() {
        Compilation compilation = compilation(
            0,
            "stamp='1.000' compile_id='1'",
            null
        );
        IMetaMember member = member(compilation);

        CompiledMethodInfo memberOnly = CompiledMethodInfo.builder()
            .methodId(UUID.randomUUID())
            .memberName(MEMBER_NAME)
            .returnTypeName(RETURN_TYPE)
            .paramTypeNames(PARAMS)
            .build();

        // Resolution needs the full signature, so a class-less report entry
        // cannot claim the event (and its fields are never borrowed).
        assertThat(CompilationTimelineExtractor.extract(
            List.of(event("1.000", EventType.QUEUE, member)),
            methods(memberOnly)
        ).get(0).getMethod()).isNull();
    }

    @Test
    void method_fields_come_from_the_report_method_even_when_member_metadata_differs() {
        // The event member is a stub whose metadata resolves to the same
        // signature key, but the method fields must come from the report's
        // CompiledMethodInfo, not from the timeline member.
        Compilation compilation = compilation(
            0,
            "stamp='1.000' compile_id='1'",
            null
        );
        IMetaMember member = member(compilation);

        CompiledMethodInfo reportMethod = CompiledMethodInfo.builder()
            .methodId(UUID.randomUUID())
            .classSignature(CLASS_NAME)
            .memberName(MEMBER_NAME)
            .returnTypeName(RETURN_TYPE)
            .paramTypeNames(PARAMS)
            .build();

        List<CompilationTimelineEvent> timeline = CompilationTimelineExtractor.extract(
            List.of(event("1.000", EventType.QUEUE, member)),
            methods(reportMethod)
        );

        assertThat(timeline.get(0).getMethod()).isNotNull();
        assertThat(timeline.get(0).getMethod().getMethodName()).isEqualTo(MEMBER_NAME);
        assertThat(timeline.get(0).getMethod().getSignature()).isEqualTo(CLASS_NAME);
        assertThat(timeline.get(0).getMethod().getReturnTypeName()).isEqualTo(RETURN_TYPE);
        assertThat(timeline.get(0).getMethod().getParamTypeNames()).containsExactly(PARAMS);
    }

    @Test
    void unspecified_method_fields_stay_null_instead_of_being_invented() {
        Compilation compilation = compilation(
            0,
            "stamp='1.000' compile_id='1'",
            null
        );
        // Member and report entry agree on a signature key with no return
        // type and no parameter list: neither may be invented for the ref.
        IMetaMember member = mock(IMetaMember.class);
        MetaClass metaClass = mock(MetaClass.class);
        when(metaClass.getFullyQualifiedName()).thenReturn(CLASS_NAME);
        when(member.getMetaClass()).thenReturn(metaClass);
        when(member.getMemberName()).thenReturn(MEMBER_NAME);
        when(member.getReturnTypeName()).thenReturn(null);
        when(member.getParamTypeNames()).thenReturn(null);
        when(member.getCompilations()).thenReturn(List.of(compilation));

        CompiledMethodInfo sparse = CompiledMethodInfo.builder()
            .methodId(UUID.randomUUID())
            .classSignature(CLASS_NAME)
            .memberName(MEMBER_NAME)
            .build();

        List<CompilationTimelineEvent> timeline = CompilationTimelineExtractor.extract(
            List.of(event("1.000", EventType.QUEUE, member)),
            methods(sparse)
        );

        assertThat(timeline.get(0).getMethod().getMethodName()).isEqualTo(MEMBER_NAME);
        assertThat(timeline.get(0).getMethod().getSignature()).isEqualTo(CLASS_NAME);
        assertThat(timeline.get(0).getMethod().getReturnTypeName()).isNull();
        assertThat(timeline.get(0).getMethod().getParamTypeNames()).isNull();
    }

    @Test
    void display_name_is_the_class_signature_when_the_member_name_is_blank() {
        Compilation compilation = compilation(
            0,
            "stamp='1.000' compile_id='1'",
            null
        );
        // Member with no member name but the same class/params/return as the
        // report entry below, so the signature key still matches.
        IMetaMember member = mock(IMetaMember.class);
        MetaClass metaClass = mock(MetaClass.class);
        when(metaClass.getFullyQualifiedName()).thenReturn(CLASS_NAME);
        when(member.getMetaClass()).thenReturn(metaClass);
        when(member.getMemberName()).thenReturn(null);
        when(member.getReturnTypeName()).thenReturn(RETURN_TYPE);
        when(member.getParamTypeNames()).thenReturn(PARAMS);
        when(member.getCompilations()).thenReturn(List.of(compilation));

        CompiledMethodInfo classOnly = CompiledMethodInfo.builder()
            .methodId(UUID.randomUUID())
            .classSignature(CLASS_NAME)
            .returnTypeName(RETURN_TYPE)
            .paramTypeNames(PARAMS)
            .build();

        List<CompilationTimelineEvent> timeline = CompilationTimelineExtractor.extract(
            List.of(event("1.000", EventType.QUEUE, member)),
            methods(classOnly)
        );

        assertThat(timeline.get(0).getMethod()).isNotNull();
        assertThat(timeline.get(0).getMethod().getMethodName()).isNull();
        assertThat(timeline.get(0).getMethod().getSignature()).isEqualTo(CLASS_NAME);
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
    void compile_ids_distinguish_multiple_attempts_of_the_same_method() {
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

        assertThat(timeline).extracting(CompilationTimelineEvent::getCompileId)
            .containsExactly("1", "1", "2", "2");
    }

    @Test
    void compile_id_comes_from_the_compilation_entity_not_the_nmethod_tag() {
        // The nmethod tag's compile_id differs on purpose: the entity's
        // compileID is authoritative and is never re-read from a stage tag.
        Compilation compilation = compilation(
            0,
            "stamp='1.000' compile_id='7' level='3'",
            "stamp='1.100' compile_id='999' level='3'"
        );
        IMetaMember member = member(compilation);

        List<CompilationTimelineEvent> timeline = CompilationTimelineExtractor.extract(
            List.of(
                event("1.000", EventType.QUEUE, member),
                event("1.100", EventType.NMETHOD_C1, member)
            ),
            null
        );

        assertThat(timeline).extracting(CompilationTimelineEvent::getCompileId)
            .containsExactly("7", "7");
    }

    @Test
    void compile_id_stays_null_when_the_compilation_carries_none() {
        Compilation compilation = compilation(
            0,
            "stamp='1.000' level='3'",
            "stamp='1.100' compile_id='9' level='3'"
        );
        IMetaMember member = member(compilation);

        List<CompilationTimelineEvent> timeline = CompilationTimelineExtractor.extract(
            List.of(
                event("1.000", EventType.QUEUE, member),
                event("1.100", EventType.NMETHOD_C1, member)
            ),
            null
        );

        // No compile_id on the queued tag means the entity has none either;
        // the nmethod tag's value is not consulted as a fallback.
        assertThat(timeline).extracting(CompilationTimelineEvent::getCompileId)
            .containsNull();
    }

    @Test
    void compile_id_stays_null_when_the_event_matches_no_compilation() {
        Compilation unrelated = compilation(
            0,
            "stamp='5.000' compile_id='9' compiler='c2' level='4'",
            "stamp='5.100' compile_id='9' compiler='c2' level='4'"
        );
        IMetaMember member = member(unrelated);

        List<CompilationTimelineEvent> timeline = CompilationTimelineExtractor.extract(
            List.of(event("1.400", EventType.QUEUE, member)),
            null
        );

        // The unrelated attempt's id is not borrowed for an unmatched event.
        assertThat(timeline.get(0).getCompileId()).isNull();
    }

    @Test
    void keeps_the_callback_order_when_timestamps_are_equal() {
        IMetaMember first = member(compilation(
            0, "stamp='1.000' compile_id='1' compiler='c1' level='3'", null
        ));
        IMetaMember second = member(compilation(
            0, "stamp='1.000' compile_id='2' compiler='c2' level='4'", null
        ));

        List<CompilationTimelineEvent> timeline = CompilationTimelineExtractor.extract(
            List.of(
                event("1.000", EventType.QUEUE, second),
                event("1.000", EventType.QUEUE, first)
            ),
            null
        );

        // Distinct levels prove the original callback order survived the sort.
        assertThat(timeline).extracting(CompilationTimelineEvent::getLevel)
            .containsExactly(Level.LEVEL_4, Level.LEVEL_3);
        assertThat(timeline).extracting(CompilationTimelineEvent::getTimestampMillis)
            .containsExactly(1000.0, 1000.0);
    }

    @Test
    void preserves_fractional_stage_stamps_and_matches_within_the_same_second() {
        // The member lists the later compilation first. Match by stage time.
        Compilation late = compilation(
            1,
            "stamp='1.900' compile_id='2' level='4'",
            "stamp='1.950' compile_id='2' level='4'"
        );
        Compilation early = compilation(
            0,
            "stamp='1.100' compile_id='1' level='3'",
            "stamp='1.200' compile_id='1' level='3'"
        );
        IMetaMember member = member(late, early);

        List<CompilationTimelineEvent> timeline = CompilationTimelineExtractor.extract(
            List.of(
                event("1.950", EventType.NMETHOD_C1, member),
                event("1.100", EventType.QUEUE, member),
                event("1.200", EventType.NMETHOD_C1, member),
                event("1.900", EventType.QUEUE, member)
            ),
            null
        );

        assertThat(timeline).extracting(CompilationTimelineEvent::getTimestampMillis)
            .containsExactly(1100.0, 1200.0, 1900.0, 1950.0);
        assertThat(timeline).extracting(CompilationTimelineEvent::getLevel)
            .containsExactly(Level.LEVEL_3, Level.LEVEL_3, Level.LEVEL_4, Level.LEVEL_4);
    }

    @Test
    void unusable_stage_stamp_falls_back_without_borrowing_metadata() {
        Compilation compilation = compilation(
            0,
            "compile_id='1' level='3'",
            "stamp='not-a-number' compile_id='1' compiler='c2' level='4'"
        );
        IMetaMember member = member(compilation);

        List<CompilationTimelineEvent> timeline = CompilationTimelineExtractor.extract(
            List.of(
                event("1.732", EventType.QUEUE, member),
                event("2.250", EventType.NMETHOD_C2, member)
            ),
            null
        );

        // Unusable stage stamps leave the event's millisecond time intact.
        assertThat(timeline.get(0).getTimestampMillis()).isEqualTo(1732.0);
        assertThat(timeline.get(0).getLevel()).isNull();
        assertThat(timeline.get(1).getTimestampMillis()).isEqualTo(2250.0);
        assertThat(timeline.get(1).getCompiler()).isNull();
        assertThat(timeline.get(1).getLevel()).isNull();
    }

    @Test
    void event_without_a_matching_compilation_keeps_no_stage_metadata() {
        Compilation unrelated = compilation(
            0,
            "stamp='5.000' compile_id='9' compiler='c2' level='4'",
            "stamp='5.100' compile_id='9' compiler='c2' level='4'"
        );
        IMetaMember member = member(unrelated);

        List<CompilationTimelineEvent> timeline = CompilationTimelineExtractor.extract(
            List.of(
                event("1.400", EventType.QUEUE, member),
                event("1.600", EventType.NMETHOD_C2, member)
            ),
            null
        );

        // No compilation matches the events' stamps: timestamps come from
        // the events themselves and nothing is borrowed from the unrelated
        // compilation at 5s.
        assertThat(timeline).hasSize(2);
        assertThat(timeline).extracting(CompilationTimelineEvent::getTimestampMillis)
            .containsExactly(1400.0, 1600.0);
        assertThat(timeline).extracting(CompilationTimelineEvent::getCompiler)
            .containsNull();
        assertThat(timeline).extracting(CompilationTimelineEvent::getLevel)
            .containsNull();
    }

    @Test
    void event_for_a_member_without_compilations_is_retained_with_fallback_stamp() {
        IMetaMember member = member();

        List<CompilationTimelineEvent> timeline = CompilationTimelineExtractor.extract(
            List.of(event("3.900", EventType.NMETHOD_C1, member)),
            null
        );

        assertThat(timeline).hasSize(1);
        assertThat(timeline.get(0).getTimestampMillis()).isEqualTo(3900.0);
        assertThat(timeline.get(0).getMethod()).isNull();
        assertThat(timeline.get(0).getCompiler()).isNull();
        assertThat(timeline.get(0).getLevel()).isNull();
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
        assertThat(event.getCompileId()).isNull();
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
        assertThat(wrapper.getTimestampMillis()).isEqualTo(1400.0);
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
        assertThat(wrapper.getTimestampMillis()).isEqualTo(2500.0);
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

    @Test
    void matched_event_uses_the_stamp_completed_stage_time() {
        // JITWatch matches by the stamp_completed-aware stage stamp; the
        // emitted timeline time must be that same matched stamp, never the
        // plain `stamp` attribute or the whole-second event stamp.
        Compilation compilation = compilation(
            0,
            "stamp='1.100' stamp_completed='1.900' compile_id='5' level='3'",
            "stamp='2.100' stamp_completed='2.900' compile_id='5' compiler='c1' level='3'"
        );
        IMetaMember member = member(compilation);

        List<CompilationTimelineEvent> timeline = CompilationTimelineExtractor.extract(
            List.of(
                event("1.900", EventType.QUEUE, member),
                event("2.900", EventType.NMETHOD_C1, member)
            ),
            null
        );

        assertThat(timeline).extracting(CompilationTimelineEvent::getTimestampMillis)
            .containsExactly(1900.0, 2900.0);
    }

    @Test
    void task_events_never_become_timeline_events_even_when_matched() {
        Compilation compilation = compilation(
            0,
            "stamp='1.000' compile_id='1' level='3'",
            "stamp='1.500' compile_id='1' compiler='c1' level='3'"
        );
        IMetaMember member = member(compilation);

        List<CompilationTimelineEvent> timeline = CompilationTimelineExtractor.extract(
            List.of(
                event("1.000", EventType.QUEUE, member),
                event("1.250", EventType.TASK, member),
                event("1.500", EventType.NMETHOD_C1, member)
            ),
            null
        );

        assertThat(timeline).hasSize(2);
        assertThat(timeline).extracting(CompilationTimelineEvent::getType)
            .containsExactly(
                CompilationTimelineEvent.Type.QUEUE,
                CompilationTimelineEvent.Type.NMETHOD
            );
    }

    @Test
    void events_sharing_a_timestamp_and_compile_id_are_both_retained() {
        Compilation compilation = compilation(
            0,
            "stamp='1.000' compile_id='7' level='3'",
            "stamp='1.000' compile_id='7' compiler='c1' level='3'"
        );
        IMetaMember member = member(compilation);

        List<CompilationTimelineEvent> timeline = CompilationTimelineExtractor.extract(
            List.of(
                event("1.000", EventType.QUEUE, member),
                event("1.000", EventType.NMETHOD_C1, member)
            ),
            null
        );

        assertThat(timeline).hasSize(2);
        assertThat(timeline).extracting(CompilationTimelineEvent::getCompileId)
            .containsExactly("7", "7");
        assertThat(timeline).extracting(CompilationTimelineEvent::getTimestampMillis)
            .containsExactly(1000.0, 1000.0);
    }
}

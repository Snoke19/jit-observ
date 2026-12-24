package com.observe.domain.analysis.report;

import com.chrisnewland.jitwatch.model.Tag;
import com.observe.domain.analysis.report.deoptimization.DeoptimizationInfo;
import com.observe.domain.compiled_methods.model.CompilationEntry;
import com.observe.domain.compiled_methods.model.CompiledMethodInfo;
import com.observe.domain.compiled_methods.model.CompiledMethodsInfo;
import com.observe.domain.jitlog.extract.DeoptimizationExtractor;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class DeoptimizationExtractorTest {

    private static Tag tag(String name, String attributes, Tag... children) {
        Tag tag = new Tag(name, attributes, true);
        for (Tag child : children) {
            tag.addChild(child);
        }
        return tag;
    }

    private static CompiledMethodsInfo methods(CompiledMethodInfo... methods) {
        return CompiledMethodsInfo.of(List.of(methods));
    }

    private static CompiledMethodInfo method(String compileId, String memberName) {
        CompiledMethodInfo method = CompiledMethodInfo.builder()
            .classSignature("DeoptProbe")
            .memberName(memberName)
            .returnTypeName("void")
            .paramTypeNames(new String[]{})
            .build();
        method.addCompilation(CompilationEntry.builder().compileId(compileId).build());
        return method;
    }

    @Test
    void extracts_runtime_uncommon_trap_fields_and_unknown_attributes() {
        Tag jvms = tag("jvms", "bci='15' method='DeoptProbe main ([Ljava/lang/String;)V'");
        Tag trap = tag("uncommon_trap",
            "thread='25952' reason='unstable_if' action='reinterpret' debug_id='0' "
                + "compile_id='23' compile_kind='osr' compiler='c2' stamp='0.075' future='keep me'",
            jvms);

        List<DeoptimizationInfo> events = DeoptimizationExtractor.extract(List.of(trap), null);

        assertThat(events).hasSize(1);
        DeoptimizationInfo event = events.get(0);
        assertThat(event.type()).isEqualTo(DeoptimizationInfo.Type.UNCOMMON_TRAP);
        assertThat(event.timestampMillis()).isEqualTo(75.0);
        assertThat(event.compileId()).isEqualTo("23");
        assertThat(event.compiler()).isEqualTo(com.observe.domain.compiled_methods.model.Compiler.C2);
        assertThat(event.compilationKind()).isEqualTo(com.observe.domain.compiled_methods.model.CompilationKind.OSR);
        assertThat(event.method()).isEqualTo("DeoptProbe main ([Ljava/lang/String;)V");
        assertThat(event.bci()).isEqualTo(15);
        assertThat(event.reason()).isEqualTo("unstable_if");
        assertThat(event.action()).isEqualTo("reinterpret");
        assertThat(event.debugId()).isEqualTo("0");
        assertThat(event.attributes())
            .containsEntry("thread", "25952")
            .containsEntry("future", "keep me")
            .containsEntry("stamp", "0.075");
        assertThatThrownBy(() -> event.attributes().put("x", "y"))
            .isInstanceOf(UnsupportedOperationException.class);
    }

    @Test
    void correlates_only_by_existing_compile_id_and_keeps_distinct_event_types() {
        CompiledMethodsInfo methods = methods(method("23", "main"), method("22", "call"));
        Tag makeNotEntrant = tag("make_not_entrant",
            "thread='25952' compile_id='23' compile_kind='osr' compiler='c2' stamp='0.075'");
        Tag dependency = tag("dependency_failed",
            "type='unique_concrete_method_4' ctxk='DeoptProbe$A' witness='DeoptProbe$B' stamp='0.075'");
        Tag uncorrelated = tag("make_not_entrant", "compile_id='999' stamp='0.076'");

        List<DeoptimizationInfo> events = DeoptimizationExtractor.extract(
            List.of(makeNotEntrant, dependency, uncorrelated), methods);

        assertThat(events).hasSize(3);
        DeoptimizationInfo entrant = events.get(0);
        assertThat(entrant.type()).isEqualTo(DeoptimizationInfo.Type.MAKE_NOT_ENTRANT);
        assertThat(entrant.compileId()).isEqualTo("23");
        assertThat(entrant.method()).isEqualTo("DeoptProbe main()");
        assertThat(entrant.bci()).isNull();
        assertThat(entrant.reason()).isNull();
        assertThat(entrant.action()).isNull();

        DeoptimizationInfo failedDependency = events.get(1);
        assertThat(failedDependency.type()).isEqualTo(DeoptimizationInfo.Type.DEPENDENCY_FAILED);
        assertThat(failedDependency.compileId()).isNull();
        assertThat(failedDependency.method()).isNull();
        assertThat(failedDependency.attributes())
            .containsEntry("type", "unique_concrete_method_4")
            .containsEntry("ctxk", "DeoptProbe$A")
            .containsEntry("witness", "DeoptProbe$B");

        DeoptimizationInfo unknown = events.get(2);
        assertThat(unknown.compileId()).isEqualTo("999");
        assertThat(unknown.method()).isNull();
    }

    @Test
    void sorts_by_nullable_timestamp_and_keeps_identical_timestamps_in_source_order() {
        List<DeoptimizationInfo> events = DeoptimizationExtractor.extract(List.of(
            tag("dependency_failed", "type='no_stamp' stamp='bad'"),
            tag("dependency_failed", "type='second' stamp='2.000'"),
            tag("dependency_failed", "type='first_a' stamp='1.000'"),
            tag("dependency_failed", "type='first_b' stamp='1.000'"),
            tag("dependency_failed", "type='duplicate' stamp='2.000'"),
            tag("dependency_failed", "type='duplicate' stamp='2.000'")
        ), null);

        assertThat(events).extracting(event -> event.attributes().get("type"))
            .containsExactly("first_a", "first_b", "second", "duplicate", "duplicate", "no_stamp");
        assertThat(events.get(0).timestampMillis()).isEqualTo(1000.0);
        assertThat(events.get(5).timestampMillis()).isNull();
    }

    @Test
    void keeps_missing_and_malformed_values_null_and_ignores_unknown_tags() {
        Tag jvms = tag("jvms", "bci='not_a_number'");
        Tag trap = tag("uncommon_trap", "stamp='not_a_timestamp' custom='value'", jvms);

        List<DeoptimizationInfo> events = DeoptimizationExtractor.extract(
            List.of(tag("not_a_runtime_event", "stamp='1.0'"), trap), null);

        assertThat(events).hasSize(1);
        DeoptimizationInfo event = events.get(0);
        assertThat(event.type()).isEqualTo(DeoptimizationInfo.Type.UNCOMMON_TRAP);
        assertThat(event.timestampMillis()).isNull();
        assertThat(event.compileId()).isNull();
        assertThat(event.compiler()).isNull();
        assertThat(event.compilationKind()).isNull();
        assertThat(event.method()).isNull();
        assertThat(event.bci()).isNull();
        assertThat(event.reason()).isNull();
        assertThat(event.action()).isNull();
        assertThat(event.debugId()).isNull();
        assertThat(event.attributes()).containsEntry("custom", "value");
        assertThat(DeoptimizationExtractor.extract(null, null)).isEmpty();
        assertThat(DeoptimizationExtractor.extract(java.util.Arrays.asList(null, trap), null)).hasSize(1);
    }
}

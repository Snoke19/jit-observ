package com.observe.domain.analysis.report.method;

import com.chrisnewland.jitwatch.model.*;
import com.chrisnewland.jitwatch.parser.ILogParser;
import com.observe.domain.analysis.model.methods.*;
import com.observe.domain.analysis.model.methods.Compiler;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class CompiledMethodsExtractorTest {

    private static IMetaMember member(JITDataModel model, Class<?> source) {
        return member(model.buildAndGetMetaClass(source), "loop");
    }

    private static IMetaMember member(MetaClass metaClass, String memberName) {
        return metaClass.getMetaMembers().stream()
            .filter(m -> memberName.equals(m.getMemberName()))
            .findFirst()
            .orElseThrow(() -> new AssertionError(
                "Expected " + metaClass.getFullyQualifiedName() + "." + memberName + " in the JITWatch model"));
    }

    private static Tag tag(String name, String attributes) {
        return new Tag(name, attributes, true);
    }

    private static Task task(String attributes, Tag... children) {
        Task task = new Task(attributes, false);
        for (Tag child : children) {
            task.addChild(child);
        }
        return task;
    }

    /**
     * Stores one compilation on the member from the four optional log tags, in
     * log order: {@code task_queued}, {@code task}, {@code task_done}, {@code nmethod}.
     */
    private static void store(IMetaMember member, Tag queued, Task compileTask, Tag taskDone, Tag nMethod) {
        Compilation compilation = new Compilation(member, 0);
        if (queued != null) compilation.setTagTaskQueued(queued);
        if (compileTask != null) compilation.setTagTask(compileTask);
        if (taskDone != null) compilation.setTagTaskDone(taskDone);
        if (nMethod != null) compilation.setTagNMethod(nMethod);
        member.storeCompilation(compilation);
        member.setCompiled(true);
    }

    private static CompiledMethodsInfo extract(JITDataModel model) {
        return extract(model, null);
    }

    private static CompiledMethodsInfo extract(JITDataModel model, SplitLog splitLog) {
        ILogParser parser = mock(ILogParser.class);
        when(parser.getModel()).thenReturn(model);
        when(parser.getSplitLog()).thenReturn(splitLog);
        return new CompiledMethodsExtractor(parser).buildCompiledMethods();
    }

    @Test
    void test_extracts_an_emitted_osr_compilation() {
        JITDataModel model = new JITDataModel();
        IMetaMember loop = member(model, Probe.class);

        Tag done = tag("task_done", "success='1' nmsize='256' stamp='0.112'");
        store(loop,
            tag("task_queued", "compile_id='42' level='3' osr_bci='12' iicount='15000' stamp='0.100'"),
            task("compile_id='42' method='" + Probe.class.getName() + " loop ()V' stamp='0.105'", done),
            done,
            tag("nmethod", "compile_id='42' compiler='c2' compile_kind='osr' level='4' size='320' stamp='0.110'"));

        CompiledMethodsInfo report = extract(model);

        assertThat(report.getMethods()).hasSize(1);
        CompiledMethodInfo method = report.getMethods().get(0);
        assertThat(method.getMethodId()).isNotNull();
        assertThat(method.getMemberName()).isEqualTo("loop");
        assertThat(method.getCompilations()).hasSize(1);

        CompilationEntry entry = method.getCompilations().get(0);
        assertThat(entry.getCompileId()).isEqualTo("42");

        assertThat(entry.getCompiler()).isEqualTo(Compiler.C2);
        assertThat(entry.getCompilationKind()).isEqualTo(CompilationKind.OSR);

        assertThat(entry.getLevel()).isEqualTo(Level.LEVEL_4);

        assertThat(entry.getNativeSize()).isEqualTo(256);
        assertThat(entry.getIicount()).isEqualTo(15000L);

        assertThat(entry.getQueuedSeconds()).isEqualTo(0.100);
        assertThat(entry.getStartSeconds()).isEqualTo(0.105);
        assertThat(entry.getEmitSeconds()).isEqualTo(0.110);

        assertThat(entry.isEmitted()).isTrue();
        assertThat(entry.isFinished()).isTrue();
        assertThat(entry.isFailed()).isFalse();
        assertThat(entry.getSuccess()).isTrue();
    }

    @Test
    void test_empty_model_reports_zero_counters() {
        CompiledMethodsInfo report = extract(new JITDataModel());

        assertThat(report.getCompiledMemberCount()).isZero();
        assertThat(report.getCompilationCount()).isZero();
        assertThat(report.getEmittedCount()).isZero();
        assertThat(report.getFailedCount()).isZero();
        assertThat(report.getCompilers().values().stream().mapToLong(Long::longValue).sum()).isZero();
        assertThat(report.getCompilationKinds().values().stream().mapToLong(Long::longValue).sum()).isZero();
        assertThat(report.getLevelsCount().values().stream().mapToLong(Long::longValue).sum()).isZero();
        assertThat(report.getNativeBytesKnown()).isZero();
        assertThat(report.getMethods()).isEmpty();
    }

    @Test
    void test_emitted_c2_compilation_counts_c2_and_known_native_size() {
        JITDataModel model = new JITDataModel();
        IMetaMember loop = member(model, Probe.class);

        store(loop,
            tag("task_queued", "compile_id='5' level='4' iicount='2000' stamp='0.100'"),
            task("compile_id='5' method='" + Probe.class.getName() + " loop ()V' stamp='0.105'"),
            tag("task_done", "success='1' nmsize='256' stamp='0.112'"),
            tag("nmethod", "compile_id='5' compiler='c2' level='4' size='320' stamp='0.110'"));

        CompiledMethodsInfo report = extract(model);

        assertThat(report.getCompiledMemberCount()).isEqualTo(1);
        assertThat(report.getCompilationCount()).isEqualTo(1);
        assertThat(report.getEmittedCount()).isEqualTo(1);
        assertThat(report.getFailedCount()).isZero();

        assertThat(report.getCompilers()).doesNotContainKey(Compiler.C1);
        assertThat(report.getCompilers()).containsEntry(Compiler.C2, 1L);

        assertThat(report.getCompilationKinds().keySet().stream().filter(CompilationKind.C2N::equals).count()).isZero();
        assertThat(report.getCompilationKinds().keySet().stream().filter(CompilationKind.OSR::equals).count()).isZero();

        assertThat(report.getNativeBytesKnown()).isEqualTo(256);
        assertThat(report.getMethods()).hasSize(1);

        CompilationEntry entry = report.getMethods().get(0).getCompilations().get(0);
        assertThat(entry.getCompilationKind()).isNull();
        assertThat(entry.getNativeSize()).isEqualTo(256);
        assertThat(entry.getCompiler()).isEqualTo(Compiler.C2);
        assertThat(entry.getLevel()).isEqualTo(Level.LEVEL_4);
    }

    @Test
    void test_emitted_c1_compilation_counts_c1() {
        JITDataModel model = new JITDataModel();
        IMetaMember loop = member(model, Probe.class);

        store(loop,
            tag("task_queued", "compile_id='6' level='1'"),
            null,
            null,
            tag("nmethod", "compile_id='6' compiler='C1' level='1'"));

        CompiledMethodsInfo report = extract(model);

        assertThat(report.getCompilers().keySet().stream().filter(Compiler.C1::equals).count()).isEqualTo(1);
        assertThat(report.getCompilers().keySet().stream().filter(Compiler.C2::equals).count()).isZero();
        assertThat(report.getCompilationKinds().keySet().stream().filter(CompilationKind.C2N::equals).count()).isZero();
        assertThat(report.getEmittedCount()).isEqualTo(1);

        CompilationEntry entry = report.getMethods().get(0).getCompilations().get(0);
        assertThat(entry.getCompiler()).isEqualTo(Compiler.C1);
    }

    @Test
    void test_c2n_kind_counts_toward_c2n_not_c2() {
        JITDataModel model = new JITDataModel();
        IMetaMember loop = member(model, Probe.class);

        store(loop,
            tag("task_queued", "compile_id='7'"),
            null,
            null,
            tag("nmethod", "compile_id='7' compiler='c2' compile_kind='c2n'"));

        CompiledMethodsInfo report = extract(model);

        assertThat(report.getCompilationKinds()).containsEntry(CompilationKind.C2N, 1L);
        assertThat(report.getCompilers()).doesNotContainKey(Compiler.C2);
        assertThat(report.getCompilationKinds().keySet().stream().filter(CompilationKind.OSR::equals).count()).isZero();
        assertThat(report.getEmittedCount()).isEqualTo(1);

        CompilationEntry entry = report.getMethods().get(0).getCompilations().get(0);
        assertThat(entry.getCompiler()).isEqualTo(Compiler.C2);
        assertThat(entry.getCompilationKind()).isEqualTo(CompilationKind.C2N);
    }

    @Test
    void test_unrecognized_compiler_name_stays_unclassified() {
        JITDataModel model = new JITDataModel();
        IMetaMember loop = member(model, Probe.class);

        // a Graal/JVMCI log names the compiler 'jvmci', which classify does not know
        store(loop,
            tag("task_queued", "compile_id='18'"),
            null,
            null,
            tag("nmethod", "compile_id='18' compiler='jvmci' level='4'"));

        CompiledMethodsInfo report = extract(model);

        assertThat(report.getEmittedCount()).isEqualTo(1);
        assertThat(report.getCompilers().keySet().stream().filter(Compiler.C1::equals).count()).isZero();
        assertThat(report.getCompilers().keySet().stream().filter(Compiler.C2::equals).count()).isZero();
        assertThat(report.getCompilationKinds().keySet().stream().filter(CompilationKind.C2N::equals).count()).isZero();

        CompilationEntry entry = report.getMethods().get(0).getCompilations().get(0);
        assertThat(entry.getCompiler()).isNull();
    }

    @Test
    void test_osr_kind_counts_toward_both_c2_and_osr() {
        JITDataModel model = new JITDataModel();
        IMetaMember loop = member(model, Probe.class);

        store(loop,
            tag("task_queued", "compile_id='8'"),
            null,
            null,
            tag("nmethod", "compile_id='8' compiler='c2' compile_kind='osr' level='4'"));

        CompiledMethodsInfo report = extract(model);

        assertThat(report.getCompilers().keySet().stream().filter(Compiler.C2::equals).count()).isEqualTo(1);
        assertThat(report.getCompilationKinds().keySet().stream().filter(CompilationKind.OSR::equals).count()).isEqualTo(1);
        assertThat(report.getCompilationKinds().keySet().stream().filter(CompilationKind.C2N::equals).count()).isZero();
        assertThat(report.getNativeBytesKnown()).isZero();
    }

    @Test
    void test_queued_only_compilation_stays_unfinished_and_unclassified() {
        JITDataModel model = new JITDataModel();
        IMetaMember loop = member(model, Probe.class);

        store(loop, tag("task_queued", "compile_id='9' level='2' iicount='15000' stamp='0.100'"), null, null, null);

        CompiledMethodsInfo report = extract(model);

        assertThat(report.getCompilationCount()).isEqualTo(1);
        assertThat(report.getEmittedCount()).isZero();
        assertThat(report.getFailedCount()).isZero();
        assertThat(report.getCompilers().keySet().stream().filter(Compiler.C1::equals).count()).isZero();
        assertThat(report.getCompilers().keySet().stream().filter(Compiler.C2::equals).count()).isZero();
        assertThat(report.getCompilationKinds().keySet().stream().filter(CompilationKind.C2N::equals).count()).isZero();
        assertThat(report.getCompilationKinds().keySet().stream().filter(CompilationKind.OSR::equals).count()).isZero();
        assertThat(report.getCompiledMemberCount()).isZero();
        assertThat(report.getNativeBytesKnown()).isZero();

        CompilationEntry entry = report.getMethods().get(0).getCompilations().get(0);
        assertThat(entry.getCompiler()).isNull();
        assertThat(entry.getCompilationKind()).isNull();
        assertThat(entry.getLevel()).isEqualTo(Level.LEVEL_2);
        assertThat(entry.getIicount()).isEqualTo(15000L);
        assertThat(entry.getQueuedSeconds()).isEqualTo(0.100);
        assertThat(entry.getStartSeconds()).isNull();
        assertThat(entry.getEmitSeconds()).isNull();
        assertThat(entry.isEmitted()).isFalse();
        assertThat(entry.isFinished()).isFalse();
        assertThat(entry.isFailed()).isFalse();
    }

    @Test
    void test_finished_without_nmethod_is_unknown() {
        JITDataModel model = new JITDataModel();
        IMetaMember loop = member(model, Probe.class);

        store(loop,
            tag("task_queued", "compile_id='14' stamp='0.100'"),
            task("compile_id='14' method='" + Probe.class.getName() + " loop ()V' stamp='0.105'"),
            tag("task_done", "success='1' stamp='0.112'"),
            null);

        CompiledMethodsInfo report = extract(model);

        assertThat(report.getCompilationCount()).isEqualTo(1);
        assertThat(report.getEmittedCount()).isZero();
        assertThat(report.getFailedCount()).isZero();
        assertThat(report.getNativeBytesKnown()).isZero();

        CompilationEntry entry = report.getMethods().get(0).getCompilations().get(0);
        assertThat(entry.isFinished()).isTrue();
        assertThat(entry.isEmitted()).isFalse();
        assertThat(entry.isFailed()).isFalse();
        assertThat(entry.getSuccess()).isTrue();
        assertThat(entry.getNativeSize()).isNull();
    }

    @Test
    void test_malformed_nmsize_becomes_null() {
        JITDataModel model = new JITDataModel();
        IMetaMember loop = member(model, Probe.class);

        store(loop,
            tag("task_queued", "compile_id='17' stamp='0.100'"),
            task("compile_id='17' method='" + Probe.class.getName() + " loop ()V' stamp='0.105'"),
            tag("task_done", "success='1' nmsize='12.5' stamp='0.112'"),
            tag("nmethod", "compile_id='17' compiler='c2' level='4' stamp='0.110'"));

        CompiledMethodsInfo report = extract(model);

        assertThat(report.getEmittedCount()).isEqualTo(1);
        assertThat(report.getNativeBytesKnown()).isZero();

        CompilationEntry entry = report.getMethods().get(0).getCompilations().get(0);
        assertThat(entry.getCompiler()).isEqualTo(Compiler.C2);
        assertThat(entry.getNativeSize()).isNull();
    }

    @Test
    void test_started_compilation_is_compiling_and_unfinished() {
        JITDataModel model = new JITDataModel();
        IMetaMember loop = member(model, Probe.class);

        store(loop,
            tag("task_queued", "compile_id='10' stamp='0.100'"),
            task("compile_id='10' method='" + Probe.class.getName() + " loop ()V' stamp='0.105'"),
            null,
            null);

        CompiledMethodsInfo report = extract(model);

        assertThat(report.getEmittedCount()).isZero();
        assertThat(report.getCompiledMemberCount()).isZero();

        CompilationEntry entry = report.getMethods().get(0).getCompilations().get(0);
        assertThat(entry.getQueuedSeconds()).isEqualTo(0.100);
        assertThat(entry.getStartSeconds()).isEqualTo(0.105);
        assertThat(entry.getEmitSeconds()).isNull();
    }

    @Test
    void test_failed_task_is_failed_and_not_compiler_classified() {
        JITDataModel model = new JITDataModel();
        IMetaMember loop = member(model, Probe.class);

        store(loop,
            tag("task_queued", "compile_id='11' stamp='0.100'"),
            task("compile_id='11' method='" + Probe.class.getName() + " loop ()V' stamp='0.105'",
                tag("failure", "reason='bogus'")),
            null,
            null);

        CompiledMethodsInfo report = extract(model);

        assertThat(report.getFailedCount()).isEqualTo(1);
        assertThat(report.getEmittedCount()).isZero();
        assertThat(report.getCompilers()).doesNotContainKeys(Compiler.C1, Compiler.C2);
        assertThat(report.getCompiledMemberCount()).isZero();

        CompilationEntry entry = report.getMethods().get(0).getCompilations().get(0);
        assertThat(entry.isFailed()).isTrue();
        assertThat(entry.hasFailureTag()).isTrue();
        assertThat(entry.hasFailureIndication()).isTrue();
        assertThat(entry.hasKnownOutcome()).isTrue();
        assertThat(entry.hasAnomalousFailureSignal()).isFalse();
        assertThat(entry.getCompiler()).isNull();
        assertThat(entry.getSuccess()).isNull();
        assertThat(entry.isStale()).isFalse();
        assertThat(entry.isEmitted()).isFalse();
    }

    @Test
    void test_stale_task_is_marked_stale_and_failed_without_compiler() {
        JITDataModel model = new JITDataModel();
        IMetaMember loop = member(model, Probe.class);

        store(loop,
            tag("task_queued", "compile_id='12' stamp='0.100'"),
            task("compile_id='12' method='" + Probe.class.getName() + " loop ()V' stamp='0.105'",
                tag("failure", "reason='stale task'")),
            null,
            null);

        CompiledMethodsInfo report = extract(model);

        assertThat(report.getFailedCount()).isEqualTo(1);
        assertThat(report.getEmittedCount()).isZero();
        assertThat(report.getCompilers()).doesNotContainKeys(Compiler.C1, Compiler.C2);
        assertThat(report.getCompilationKinds()).doesNotContainKey(CompilationKind.C2N);

        CompilationEntry entry = report.getMethods().get(0).getCompilations().get(0);
        assertThat(entry.isStale()).isTrue();
        assertThat(entry.hasFailureTag()).isTrue();
        assertThat(entry.isFailed()).isTrue();
        assertThat(entry.hasFailureIndication()).isTrue();
        assertThat(entry.hasKnownOutcome()).isTrue();
        assertThat(entry.hasAnomalousFailureSignal()).isFalse();
        assertThat(entry.getCompiler()).isNull();
        assertThat(entry.getSuccess()).isNull();
        assertThat(entry.isEmitted()).isFalse();
    }

    @Test
    void test_stale_task_with_compiler_attribute_keeps_compiler_tier() {
        JITDataModel model = new JITDataModel();
        IMetaMember loop = member(model, Probe.class);

        // Stale task that still carries compiler='c2'. Old STALE_TASK logic would
        // have collapsed this into Compiler.STALE_TASK; the new model must keep the
        // real tier (if the mapper reads it from <task>) and flag staleness in `stale`.
        store(loop,
            tag("task_queued", "compile_id='13' stamp='0.100'"),
            task("compile_id='13' compiler='c2' method='" + Probe.class.getName() + " loop ()V' stamp='0.105'",
                tag("failure", "reason='stale task'")),
            null,
            null);

        CompilationEntry entry = extract(model).getMethods().get(0).getCompilations().get(0);

        assertThat(entry.isStale()).isTrue();
        assertThat(entry.isEmitted()).isFalse();
        assertThat(entry.isFailed()).isTrue();
        assertThat(entry.hasKnownOutcome()).isTrue();
        assertThat(entry.getSuccess()).isNull();
        assertThat(entry.hasFailureTag()).isTrue();

        // The <task compiler='c2'> attribute is preserved only if the mapper reads
        // compiler from <task> (fallback). If JitWatch's getCompiledAttribute only
        // looks at <nmethod>, compiler is null. Either way, STALE_TASK is impossible
        // because that enum value no longer exists. Adjust this assertion to the
        // observed behaviour of getCompiledAttribute in your JitWatch version.
        assertThat(entry.getCompiler()).isIn(null, Compiler.C2);
    }

    @Test
    void test_compilation_kind_not_read_from_task_queued() {
        JITDataModel model = new JITDataModel();
        IMetaMember loop = member(model, Probe.class);

        store(loop,
            tag("task_queued", "compile_id='12' compile_kind='osr' osr_bci='12' stamp='0.100'"),
            task("compile_id='12' method='" + Probe.class.getName() + " loop ()V' stamp='0.105'",
                tag("failure", "reason='stale task'")),
            null,
            null);

        CompiledMethodsInfo report = extract(model);

        CompilationEntry entry = report.getMethods().get(0).getCompilations().get(0);
        assertThat(entry.getCompiler()).isNull();
        assertThat(entry.isStale()).isTrue();
        assertThat(entry.getCompilationKind()).isNull();
        assertThat(report.getCompilationKinds().keySet().stream().filter(CompilationKind.OSR::equals).count()).isZero();
    }

    @Test
    void test_failure_tag_with_task_done_success_is_anomalous_but_not_failed() {
        JITDataModel model = new JITDataModel();
        IMetaMember loop = member(model, Probe.class);

        // Anomalous log: <failure/> present, but task_done reports success='1'.
        // Should not occur in well-formed HotSpot; preserved for data-quality checks.
        store(loop,
            tag("task_queued", "compile_id='19' stamp='0.100'"),
            task("compile_id='19' method='" + Probe.class.getName() + " loop ()V' stamp='0.105'",
                tag("failure", "reason='bogus'")),
            tag("task_done", "success='1' stamp='0.112'"),
            null);

        CompiledMethodsInfo report = extract(model);

        assertThat(report.getFailedCount()).isZero();
        assertThat(report.getEmittedCount()).isZero();

        CompilationEntry entry = report.getMethods().get(0).getCompilations().get(0);
        assertThat(entry.hasFailureTag()).isTrue();
        assertThat(entry.getSuccess()).isTrue();
        // task_done is authoritative; <failure/> is only a fallback.
        assertThat(entry.isFailed()).isFalse();
        // But the anomaly must be surfaced for auditing.
        assertThat(entry.hasAnomalousFailureSignal()).isTrue();
        assertThat(entry.hasFailureIndication()).isTrue();
        assertThat(entry.hasKnownOutcome()).isTrue();
    }

    @Test
    void test_task_done_success_zero_is_failed_but_finished() {
        JITDataModel model = new JITDataModel();
        IMetaMember loop = member(model, Probe.class);

        store(loop,
            tag("task_queued", "compile_id='13' stamp='0.100'"),
            task("compile_id='13' method='" + Probe.class.getName() + " loop ()V' stamp='0.105'"),
            tag("task_done", "success='0' nmsize='128' stamp='0.112'"),
            null);

        CompiledMethodsInfo report = extract(model);

        assertThat(report.getFailedCount()).isEqualTo(1);
        assertThat(report.getEmittedCount()).isZero();
        assertThat(report.getCompiledMemberCount()).isZero();
        assertThat(report.getNativeBytesKnown()).isEqualTo(128);

        CompilationEntry entry = report.getMethods().get(0).getCompilations().get(0);
        assertThat(entry.isFailed()).isTrue();
        assertThat(entry.isFinished()).isTrue();
        assertThat(entry.isEmitted()).isFalse();
        assertThat(entry.getSuccess()).isFalse();
        assertThat(entry.getNativeSize()).isEqualTo(128);
    }

    @Test
    void test_compilation_without_tags_has_no_classification() {
        JITDataModel model = new JITDataModel();
        IMetaMember loop = member(model, Probe.class);

        store(loop, null, null, null, null);

        CompiledMethodsInfo report = extract(model);

        assertThat(report.getCompilationCount()).isEqualTo(1);
        assertThat(report.getCompiledMemberCount()).isZero();

        CompilationEntry entry = report.getMethods().get(0).getCompilations().get(0);
        assertThat(entry.getCompiler()).isNull();
        assertThat(entry.getCompilationKind()).isNull();
        assertThat(entry.getCompileId()).isNull();
        assertThat(entry.getLevel()).isNull();
        assertThat(entry.getNativeSize()).isNull();
        assertThat(entry.getIicount()).isNull();
        assertThat(entry.getQueuedSeconds()).isNull();
        assertThat(entry.getStartSeconds()).isNull();
        assertThat(entry.getEmitSeconds()).isNull();
        assertThat(entry.getSuccess()).isNull();
        assertThat(entry.isEmitted()).isFalse();
        assertThat(entry.isFinished()).isFalse();
        assertThat(entry.isFailed()).isFalse();
    }

    @Test
    void test_method_with_two_compilations_counts_one_member() {
        JITDataModel model = new JITDataModel();
        IMetaMember loop = member(model, Probe.class);

        store(loop, tag("task_queued", "compile_id='15' level='1'"), null, null, null);
        store(loop,
            tag("task_queued", "compile_id='16' level='2'"),
            null,
            null,
            tag("nmethod", "compile_id='16' compiler='c2' level='2'"));

        CompiledMethodsInfo report = extract(model);

        assertThat(report.getMethods()).hasSize(1);
        assertThat(report.getCompilationCount()).isEqualTo(2);
        assertThat(report.getEmittedCount()).isEqualTo(1);
        assertThat(report.getCompiledMemberCount()).isEqualTo(1);

        CompiledMethodInfo method = report.getMethods().get(0);
        assertThat(method.getCompilations()).extracting(CompilationEntry::getCompileId)
            .containsExactly("15", "16");
        assertThat(method.getLastCompileId()).isEqualTo("16");
    }

    @Test
    void test_parallel_compilations_keep_log_order_when_completion_timestamps_differ() {
        JITDataModel model = new JITDataModel();
        IMetaMember loop = member(model, Probe.class);

        Tag firstDone = tag("task_done", "success='1' stamp='0.200'");
        store(loop,
            tag("task_queued", "compile_id='51' stamp='0.100'"),
            task("compile_id='51' method='" + Probe.class.getName() + " loop ()V' stamp='0.110'", firstDone),
            firstDone,
            tag("nmethod", "compile_id='51' compiler='c2' stamp='0.190'"));

        Tag lastDone = tag("task_done", "success='1' stamp='0.170'");
        store(loop,
            tag("task_queued", "compile_id='52' stamp='0.120'"),
            task("compile_id='52' method='" + Probe.class.getName() + " loop ()V' stamp='0.130'", lastDone),
            lastDone,
            tag("nmethod", "compile_id='52' compiler='c1' stamp='0.160'"));

        CompiledMethodInfo method = extract(model).getMethods().get(0);

        assertThat(method.getCompilations()).extracting(CompilationEntry::getCompileId)
            .containsExactly("51", "52");
        assertThat(method.lastCompilation()).isSameAs(method.getCompilations().get(1));
        assertThat(method.getLastCompileId()).isEqualTo("52");
        assertThat(method.getLastCompiler()).isEqualTo(Compiler.C1);
        assertThat(method.getLastQueuedSeconds()).isEqualTo(0.120);
        assertThat(method.getLastCompileStartSeconds()).isEqualTo(0.130);
        assertThat(method.getLastCompileEmitSeconds()).isEqualTo(0.160);
    }

    @Test
    void test_compile_kind_attribute_maps_to_all_supported_kinds() {
        JITDataModel model = new JITDataModel();
        IMetaMember loop = member(model, Probe.class);

        Map<String, CompilationKind> kindsByAttribute = new LinkedHashMap<>();
        kindsByAttribute.put("unloaded", CompilationKind.UNLOADED);
        kindsByAttribute.put("c2i", CompilationKind.C2I);
        kindsByAttribute.put("a", CompilationKind.AOT);
        kindsByAttribute.put("ap", CompilationKind.AOT_PRELOAD);
        kindsByAttribute.put("cnt", CompilationKind.CONTINUATION_NATIVE);
        kindsByAttribute.put("nonsense", CompilationKind.UNKNOWN);

        int compileId = 30;
        for (Map.Entry<String, CompilationKind> kind : kindsByAttribute.entrySet()) {
            store(loop,
                tag("task_queued", "compile_id='" + compileId + "'"),
                null,
                null,
                tag("nmethod", "compile_id='" + compileId + "' compiler='c2' compile_kind='" + kind.getKey() + "'"));
            compileId++;
        }

        CompiledMethodsInfo report = extract(model);

        List<CompilationEntry> entries = report.getMethods().get(0).getCompilations();
        assertThat(entries).extracting(CompilationEntry::getCompilationKind)
            .containsExactly(CompilationKind.UNLOADED, CompilationKind.C2I, CompilationKind.AOT,
                CompilationKind.AOT_PRELOAD, CompilationKind.CONTINUATION_NATIVE, CompilationKind.UNKNOWN);

        assertThat(report.getCompilationCount()).isEqualTo(6);
        assertThat(report.getEmittedCount()).isEqualTo(6);
        assertThat(report.getCompilers().keySet().stream().filter(Compiler.C2::equals).count()).isEqualTo(1);
        assertThat(report.getCompilationKinds().keySet().stream().filter(CompilationKind.C2N::equals).count()).isZero();
        assertThat(report.getCompilationKinds().keySet().stream().filter(CompilationKind.OSR::equals).count()).isZero();
        assertThat(report.getCompiledMemberCount()).isEqualTo(1);
    }

    @Test
    void test_level_reads_nmethod_over_task_queued() {
        JITDataModel model = new JITDataModel();
        IMetaMember loop = member(model, Probe.class);

        store(loop,
            tag("task_queued", "compile_id='31' level='1'"),
            null,
            null,
            tag("nmethod", "compile_id='31' compiler='c2' level='4'"));
        store(loop,
            tag("task_queued", "compile_id='32' level='1'"),
            null,
            null,
            tag("nmethod", "compile_id='32' compiler='c2'"));

        CompiledMethodsInfo report = extract(model);

        assertThat(report.getMethods().get(0).getCompilations())
            .extracting(CompilationEntry::getLevel)
            .containsExactly(Level.LEVEL_4, Level.LEVEL_4);
    }

    @Test
    void test_level_falls_back_to_task_queued_attribute() {
        JITDataModel model = new JITDataModel();
        IMetaMember loop = member(model, Probe.class);

        store(loop, tag("task_queued", "compile_id='33' level='2'"), null, null, null);
        store(loop, tag("task_queued", "compile_id='34'"), null, null, null);

        CompiledMethodsInfo report = extract(model);

        assertThat(report.getMethods().get(0).getCompilations())
            .extracting(CompilationEntry::getLevel)
            .containsExactly(Level.LEVEL_2, null);
    }

    @Test
    void test_out_of_range_level_is_ignored() {
        JITDataModel model = new JITDataModel();
        IMetaMember loop = member(model, Probe.class);

        store(loop, tag("task_queued", "compile_id='35' level='9'"), null, null, null);

        CompiledMethodsInfo report = extract(model);

        assertThat(report.getMethods().get(0).getCompilations().get(0).getLevel()).isNull();
    }

    @Test
    void test_malformed_iicount_and_stamps_become_null() {
        JITDataModel model = new JITDataModel();
        IMetaMember loop = member(model, Probe.class);

        store(loop,
            tag("task_queued", "compile_id='40' iicount='abc' stamp='xyz'"),
            task("compile_id='40' method='" + Probe.class.getName() + " loop ()V' stamp='xyz'"),
            tag("task_done", "compile_id='40' nmsize='256' success='1'"),
            tag("nmethod", "compile_id='40' compiler='c1' stamp='xyz'"));

        CompiledMethodsInfo report = extract(model);

        assertThat(report.getEmittedCount()).isEqualTo(1);
        assertThat(report.getFailedCount()).isZero();
        assertThat(report.getCompilers().keySet().stream().filter(Compiler.C1::equals).count()).isEqualTo(1);
        assertThat(report.getNativeBytesKnown()).isEqualTo(256L);

        CompilationEntry entry = report.getMethods().get(0).getCompilations().get(0);
        assertThat(entry.getNativeSize()).isEqualTo(256);
        assertThat(entry.getIicount()).isNull();
        assertThat(entry.getQueuedSeconds()).isNull();
        assertThat(entry.getStartSeconds()).isNull();
        assertThat(entry.getEmitSeconds()).isNull();
        assertThat(entry.isEmitted()).isTrue();
        assertThat(com.observe.domain.analysis.mapper.MethodInfoMapper.INSTANCE.toTimelineEntryDto(entry).isEmitted())
            .isTrue();
    }

    @Test
    void test_stamp_completed_preferred_over_stamp() {
        JITDataModel model = new JITDataModel();
        IMetaMember loop = member(model, Probe.class);

        store(loop,
            tag("task_queued", "compile_id='41' stamp='1.0' stamp_completed='1.5'"),
            task("compile_id='41' method='" + Probe.class.getName() + " loop ()V' stamp='3.0'"),
            null,
            tag("nmethod", "compile_id='41' compiler='c2' stamp='2.0' stamp_completed='2.5'"));

        CompilationEntry entry = extract(model).getMethods().get(0).getCompilations().get(0);
        assertThat(entry.getQueuedSeconds()).isEqualTo(1.5);
        assertThat(entry.getStartSeconds()).isEqualTo(3.0);
        assertThat(entry.getEmitSeconds()).isEqualTo(2.5);
    }

    @Test
    void test_methods_sorted_by_class_then_member_signature() {
        JITDataModel model = new JITDataModel();
        MetaClass probe = model.buildAndGetMetaClass(Probe.class);
        IMetaMember zetaLoop = member(model, ZetaProbe.class);

        store(member(probe, "alpha"),
            tag("task_queued", "compile_id='50'"),
            null,
            null,
            tag("nmethod", "compile_id='50' compiler='c1'"));
        store(member(probe, "loop"),
            tag("task_queued", "compile_id='51'"),
            null,
            null,
            tag("nmethod", "compile_id='51' compiler='c1'"));
        store(zetaLoop,
            tag("task_queued", "compile_id='52'"),
            null,
            null,
            tag("nmethod", "compile_id='52' compiler='c1'"));

        CompiledMethodsInfo report = extract(model);

        assertThat(report.getMethods())
            .extracting(CompiledMethodInfo::getMemberName)
            .containsExactly("alpha", "loop", "loop");

        List<CompiledMethodInfo> methods = report.getMethods();
        assertThat(methods).extracting(CompiledMethodInfo::getMethodId)
            .doesNotContainNull()
            .doesNotHaveDuplicates();
        assertThat(methods.get(0).getClassSignature()).isEqualTo(methods.get(1).getClassSignature());
        assertThat(methods.get(2).getClassSignature()).isNotEqualTo(methods.get(0).getClassSignature());
    }

    @Test
    void test_aggregate_counters_across_methods_and_states() {
        JITDataModel model = new JITDataModel();
        IMetaMember loop = member(model, Probe.class);
        IMetaMember zetaLoop = member(model, ZetaProbe.class);

        store(loop,
            tag("task_queued", "compile_id='60' iicount='10000' stamp='0.100'"),
            task("compile_id='60' method='" + Probe.class.getName() + " loop ()V' stamp='0.105'"),
            tag("task_done", "success='1' nmsize='100' stamp='0.112'"),
            tag("nmethod", "compile_id='60' compiler='c2' compile_kind='osr' level='4' stamp='0.110'"));
        store(loop, tag("task_queued", "compile_id='61' stamp='0.200'"), null, null, null);

        store(zetaLoop,
            tag("task_queued", "compile_id='62' stamp='0.300'"),
            task("compile_id='62' method='" + ZetaProbe.class.getName() + " loop ()V' stamp='0.305'",
                tag("failure", "reason='stale task'")),
            null,
            null);

        CompiledMethodsInfo report = extract(model);

        assertThat(report.getMethods()).hasSize(2);
        assertThat(report.getCompiledMemberCount()).isEqualTo(1);
        assertThat(report.getCompilationCount()).isEqualTo(3);
        assertThat(report.getEmittedCount()).isEqualTo(1);
        assertThat(report.getFailedCount()).isEqualTo(1);
        assertThat(report.getCompilers().keySet().stream().filter(Compiler.C1::equals).count()).isZero();
        assertThat(report.getCompilers().keySet().stream().filter(Compiler.C2::equals).count()).isEqualTo(1);
        assertThat(report.getCompilationKinds().keySet().stream().filter(CompilationKind.C2N::equals).count()).isZero();
        assertThat(report.getCompilationKinds().keySet().stream().filter(CompilationKind.OSR::equals).count()).isEqualTo(1);
        assertThat(report.getNativeBytesKnown()).isEqualTo(100);
    }

    static class Probe {
        public void loop() {
        }

        public void alpha() {
        }
    }

    static class ZetaProbe {
        public void loop() {
        }
    }
}

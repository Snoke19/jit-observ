package com.observe.infrastructure.jitlog.extract.methods;

import com.chrisnewland.jitwatch.loader.BytecodeLoader;
import com.chrisnewland.jitwatch.model.*;
import com.chrisnewland.jitwatch.model.bytecode.BytecodeInstruction;
import com.chrisnewland.jitwatch.model.bytecode.ClassBC;
import com.chrisnewland.jitwatch.model.bytecode.MemberBytecode;
import com.observe.domain.compiled_methods.mapper.MethodInfoMapper;
import com.observe.domain.compiled_methods.model.*;
import com.observe.domain.compiled_methods.model.Compiler;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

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
        return CompiledMethodsExtractor.extract(model, List.of());
    }

    @Test
    void test_extracts_an_emitted_osr_compilation() {
        JITDataModel model = new JITDataModel();
        IMetaMember loop = member(model, Probe.class);

        Tag done = tag("task_done", "success='1' nmsize='256' count='4000' backedge_count='25' stamp='0.112'");
        store(loop,
            tag("task_queued", "compile_id='42' compile_kind='osr' level='3' osr_bci='12' iicount='15000' stamp='0.100'"),
            task("compile_id='42' method='" + Probe.class.getName() + " loop ()V' bytes='320'"
                + " count='3500' backedge_count='20' blocking='1' stamp='0.105'", done),
            done,
            tag("nmethod", "compile_id='42' compiler='c2' compile_kind='osr' level='4' size='320' stamp='0.110'"));

        CompiledMethodsInfo report = extract(model);

        assertThat(report.getMethods()).hasSize(1);
        CompiledMethodInfo method = report.getMethods().get(0);
        assertThat(method.getMethodId()).isNotNull();
        assertThat(method.getMemberName()).isEqualTo("loop");
        assertThat(method.getCompilationEntries()).hasSize(1);

        CompilationEntry entry = method.getCompilationEntries().get(0);
        assertThat(entry.getCompileId()).isEqualTo("42");

        assertThat(entry.getNmethod().getCompiler()).isEqualTo(Compiler.C2);
        assertThat(entry.getNmethod().getCompilationKind()).isEqualTo(CompilationKind.OSR);

        assertThat(entry.getLevel()).isEqualTo(Level.LEVEL_4);

        assertThat(entry.getQueued().getStampMillis()).isEqualTo(100.0);
        assertThat(entry.getQueued().getLevel()).isEqualTo(Level.LEVEL_3);
        assertThat(entry.getQueued().getAttributes())
            .containsEntry("compile_kind", "osr")
            .containsEntry("osr_bci", "12");
        assertThat(entry.getQueued().getIicount()).isEqualTo(15000L);

        assertThat(entry.getTask().getStampMillis()).isEqualTo(105.0);
        assertThat(entry.getTask().getAttributes())
            .containsEntry("bytes", "320")
            .containsEntry("count", "3500")
            .containsEntry("backedge_count", "20")
            .containsEntry("blocking", "1");

        assertThat(entry.getTaskDone().getAttributes())
            .containsEntry("stamp", "0.112")
            .containsEntry("count", "4000")
            .containsEntry("backedge_count", "25");
        assertThat(entry.getTaskDone().getSuccess()).isTrue();
        assertThat(entry.getTaskDone().getStampMillis()).isEqualTo(112.0);
        assertThat(entry.getTaskDone().getNativeSize()).isEqualTo(256L);

        assertThat(entry.getNmethod().getStampMillis()).isEqualTo(110.0);
        assertThat(entry.getNmethod().getCompiler()).isEqualTo(Compiler.C2);
        assertThat(entry.getNmethod().getCompilationKind()).isEqualTo(CompilationKind.OSR);
        assertThat(entry.getNmethod().getLevel()).isEqualTo(Level.LEVEL_4);
        assertThat(entry.getNmethod().getAttributes()).containsEntry("size", "320");

        assertThat(entry.getTaskDone().getNativeSize()).isEqualTo(256L);
        assertThat(entry.getTask().getIicount()).isNull();
        assertThat(entry.getQueued().getIicount()).isEqualTo(15000L);

        assertThat(entry.getQueued().getStampMillis()).isEqualTo(100.0);
        assertThat(entry.getTask().getStampMillis()).isEqualTo(105.0);
        assertThat(entry.getNmethod().getStampMillis()).isEqualTo(110.0);

        assertThat(entry.isEmitted()).isTrue();
        assertThat(entry.isFinished()).isTrue();
    }

    @Test
    void test_stage_attributes_never_fall_back_across_tags() {
        JITDataModel model = new JITDataModel();
        IMetaMember loop = member(model, Probe.class);

        Tag doneWithoutCounts = tag("task_done", "success='1' stamp='0.112'");
        store(loop,
            tag("task_queued", "compile_id='70' count='50' backedge_count='3' blocking='1' stamp='0.100'"),
            task("compile_id='70' method='" + Probe.class.getName() + " loop ()V'"
                + " count='100' backedge_count='7' stamp='0.105'", doneWithoutCounts),
            doneWithoutCounts,
            null);

        store(loop,
            tag("task_queued", "compile_id='71' stamp='0.200'"),
            task("compile_id='71' method='" + Probe.class.getName() + " loop ()V'"
                + " count='200' backedge_count='9' stamp='0.205'"),
            tag("task_done", "success='1' count='201' backedge_count='10' stamp='0.212'"),
            null);

        List<CompilationEntry> entries = extract(model).getMethods().get(0).getCompilationEntries();

        CompilationEntry first = entries.get(0);
        assertThat(first.getQueued().getAttributes())
            .containsEntry("count", "50")
            .containsEntry("backedge_count", "3")
            .containsEntry("blocking", "1");
        assertThat(first.getTask().getAttributes())
            .containsEntry("count", "100")
            .containsEntry("backedge_count", "7")
            .doesNotContainKey("blocking");
        assertThat(first.getTaskDone().getAttributes())
            .containsEntry("success", "1")
            .doesNotContainKeys("count", "backedge_count");
        assertThat(first.getNmethod()).isNull();

        CompilationEntry second = entries.get(1);
        assertThat(second.getQueued().getAttributes()).doesNotContainKey("count");
        assertThat(second.getTask().getAttributes())
            .containsEntry("count", "200")
            .containsEntry("backedge_count", "9");
        assertThat(second.getTaskDone().getAttributes())
            .containsEntry("count", "201")
            .containsEntry("backedge_count", "10");
    }

    @Test
    void test_empty_model_reports_zero_counters() {
        CompiledMethodsInfo report = extract(new JITDataModel());

        assertThat(report.getCompiledMemberCount()).isZero();
        assertThat(report.getCompilationCount()).isZero();
        assertThat(report.getEmittedCount()).isZero();
        assertThat(report.getFailedCount()).isZero();
        assertThat(report.getStaleCount()).isZero();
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

        assertThat(report.getCompilers()).doesNotContainKey(Compiler.C1);
        assertThat(report.getCompilers()).containsEntry(Compiler.C2, 1L);

        assertThat(report.getCompilationKinds().keySet().stream().filter(CompilationKind.C2N::equals).count()).isZero();
        assertThat(report.getCompilationKinds().keySet().stream().filter(CompilationKind.OSR::equals).count()).isZero();

        assertThat(report.getNativeBytesKnown()).isEqualTo(256);
        assertThat(report.getMethods()).hasSize(1);

        CompilationEntry entry = report.getMethods().get(0).getCompilationEntries().get(0);
        assertThat(entry.getNmethod().getCompilationKind()).isNull();
        assertThat(entry.getTaskDone().getNativeSize()).isEqualTo(256);
        assertThat(entry.getNmethod().getCompiler()).isEqualTo(Compiler.C2);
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

        CompilationEntry entry = report.getMethods().get(0).getCompilationEntries().get(0);
        assertThat(entry.getNmethod().getCompiler()).isEqualTo(Compiler.C1);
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

        CompilationEntry entry = report.getMethods().get(0).getCompilationEntries().get(0);
        assertThat(entry.getNmethod().getCompiler()).isEqualTo(Compiler.C2);
        assertThat(entry.getNmethod().getCompilationKind()).isEqualTo(CompilationKind.C2N);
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

        CompilationEntry entry = report.getMethods().get(0).getCompilationEntries().get(0);
        assertThat(entry.getNmethod().getCompiler()).isNull();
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

        store(loop, tag("task_queued", "compile_id='9' level='2' iicount='15000' blocking='1' stamp='0.100'"), null, null, null);

        CompiledMethodsInfo report = extract(model);

        assertThat(report.getCompilationCount()).isEqualTo(1);
        assertThat(report.getEmittedCount()).isZero();
        assertThat(report.getCompilers().keySet().stream().filter(Compiler.C1::equals).count()).isZero();
        assertThat(report.getCompilers().keySet().stream().filter(Compiler.C2::equals).count()).isZero();
        assertThat(report.getCompilationKinds().keySet().stream().filter(CompilationKind.C2N::equals).count()).isZero();
        assertThat(report.getCompilationKinds().keySet().stream().filter(CompilationKind.OSR::equals).count()).isZero();
        assertThat(report.getCompiledMemberCount()).isZero();
        assertThat(report.getNativeBytesKnown()).isZero();

        CompilationEntry entry = report.getMethods().get(0).getCompilationEntries().get(0);
        assertThat(entry.getNmethod()).isNull();
        assertThat(entry.getLevel()).isEqualTo(Level.LEVEL_2);
        assertThat(entry.getQueued().getAttributes()).containsEntry("blocking", "1");
        assertThat(entry.getQueued().getIicount()).isEqualTo(15000L);
        assertThat(entry.getTask()).isNull();
        assertThat(entry.getTaskDone()).isNull();
        assertThat(entry.getQueued().getStampMillis()).isEqualTo(100.0);
        assertThat(entry.isEmitted()).isFalse();
        assertThat(entry.isFinished()).isFalse();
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
        assertThat(report.getNativeBytesKnown()).isZero();

        CompilationEntry entry = report.getMethods().get(0).getCompilationEntries().get(0);
        assertThat(entry.isFinished()).isTrue();
        assertThat(entry.isEmitted()).isFalse();
        assertThat(entry.getTaskDone().getSuccess()).isTrue();
        assertThat(entry.getTaskDone().getNativeSize()).isNull();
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

        CompilationEntry entry = report.getMethods().get(0).getCompilationEntries().get(0);
        assertThat(entry.getNmethod().getCompiler()).isEqualTo(Compiler.C2);
        assertThat(entry.getTaskDone().getNativeSize()).isNull();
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
        assertThat(report.getFailedCount()).isZero();
        assertThat(report.getStaleCount()).isZero();

        CompilationEntry entry = report.getMethods().get(0).getCompilationEntries().get(0);
        assertThat(entry.getQueued().getStampMillis()).isEqualTo(100.0);
        assertThat(entry.getTask().getStampMillis()).isEqualTo(105.0);
        assertThat(entry.getNmethod()).isNull();
    }

    @Test
    void test_failure_tag_without_task_done_leaves_task_success_unset() {
        JITDataModel model = new JITDataModel();
        IMetaMember loop = member(model, Probe.class);

        store(loop,
            tag("task_queued", "compile_id='11' stamp='0.100'"),
            task("compile_id='11' method='" + Probe.class.getName() + " loop ()V' stamp='0.105'",
                tag("failure", "reason='bogus'")),
            null,
            null);

        CompiledMethodsInfo report = extract(model);

        assertThat(report.getEmittedCount()).isZero();
        assertThat(report.getCompilers()).doesNotContainKeys(Compiler.C1, Compiler.C2);
        assertThat(report.getCompiledMemberCount()).isZero();

        CompilationEntry entry = report.getMethods().get(0).getCompilationEntries().get(0);
        assertThat(entry.getNmethod()).isNull();
        assertThat(entry.getTaskDone()).isNull();
        assertThat(entry.getTask().isStale()).isFalse();
        assertThat(entry.isEmitted()).isFalse();
        assertThat(report.getFailedCount()).isZero();
    }

    @Test
    void test_stale_task_is_marked_stale_without_compiler() {
        JITDataModel model = new JITDataModel();
        IMetaMember loop = member(model, Probe.class);

        store(loop,
            tag("task_queued", "compile_id='12' stamp='0.100'"),
            task("compile_id='12' method='" + Probe.class.getName() + " loop ()V' stamp='0.105'",
                tag("failure", "reason='stale task'")),
            null,
            null);

        CompiledMethodsInfo report = extract(model);

        assertThat(report.getEmittedCount()).isZero();
        assertThat(report.getCompilers()).doesNotContainKeys(Compiler.C1, Compiler.C2);
        assertThat(report.getCompilationKinds()).doesNotContainKey(CompilationKind.C2N);

        CompilationEntry entry = report.getMethods().get(0).getCompilationEntries().get(0);
        assertThat(entry.getTask().isStale()).isTrue();
        assertThat(entry.getNmethod()).isNull();
        assertThat(entry.getTaskDone()).isNull();
        assertThat(entry.isEmitted()).isFalse();
        assertThat(report.getFailedCount()).isZero();
        assertThat(report.getStaleCount()).isEqualTo(1);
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

        CompilationEntry entry = extract(model).getMethods().get(0).getCompilationEntries().get(0);

        assertThat(entry.getTask().isStale()).isTrue();
        assertThat(entry.isEmitted()).isFalse();
        assertThat(entry.getTaskDone()).isNull();
        assertThat(entry.getTask().getCompiler()).isEqualTo(Compiler.C2);
        assertThat(entry.getNmethod()).isNull();
        assertThat(entry.getQueued().getCompiler()).isNull();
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

        CompilationEntry entry = report.getMethods().get(0).getCompilationEntries().get(0);
        assertThat(entry.getNmethod()).isNull();
        assertThat(entry.getTask().isStale()).isTrue();
        assertThat(report.getCompilationKinds().keySet().stream().filter(CompilationKind.OSR::equals).count()).isZero();
    }

    @Test
    void test_task_done_success_wins_over_failure_tag() {
        JITDataModel model = new JITDataModel();
        IMetaMember loop = member(model, Probe.class);

        // task_done is authoritative: a stray <failure/> must not flip the outcome.
        store(loop,
            tag("task_queued", "compile_id='19' stamp='0.100'"),
            task("compile_id='19' method='" + Probe.class.getName() + " loop ()V' stamp='0.105'",
                tag("failure", "reason='bogus'")),
            tag("task_done", "success='1' stamp='0.112'"),
            null);

        CompiledMethodsInfo report = extract(model);

        assertThat(report.getEmittedCount()).isZero();
        assertThat(report.getFailedCount()).isZero();

        CompilationEntry entry = report.getMethods().get(0).getCompilationEntries().get(0);
        assertThat(entry.getTaskDone().getSuccess()).isTrue();
        assertThat(entry.getTaskDone().isTaskFailed()).isFalse();
    }

    @Test
    void test_task_done_success_zero_records_failure_and_finishes() {
        JITDataModel model = new JITDataModel();
        IMetaMember loop = member(model, Probe.class);

        store(loop,
            tag("task_queued", "compile_id='13' stamp='0.100'"),
            task("compile_id='13' method='" + Probe.class.getName() + " loop ()V' stamp='0.105'"),
            tag("task_done", "success='0' nmsize='128' stamp='0.112'"),
            null);

        CompiledMethodsInfo report = extract(model);

        assertThat(report.getEmittedCount()).isZero();
        assertThat(report.getCompiledMemberCount()).isZero();
        assertThat(report.getNativeBytesKnown()).isEqualTo(128);
        assertThat(report.getFailedCount()).isEqualTo(1);
        assertThat(report.getStaleCount()).isZero();

        CompilationEntry entry = report.getMethods().get(0).getCompilationEntries().get(0);
        assertThat(entry.isFinished()).isTrue();
        assertThat(entry.isEmitted()).isFalse();
        assertThat(entry.getTaskDone().isTaskFailed()).isTrue();
        assertThat(entry.getTaskDone().getSuccess()).isFalse();
        assertThat(entry.getTaskDone().getNativeSize()).isEqualTo(128);
    }

    @Test
    void test_compilation_without_tags_has_no_classification() {
        JITDataModel model = new JITDataModel();
        IMetaMember loop = member(model, Probe.class);

        store(loop, null, null, null, null);

        CompiledMethodsInfo report = extract(model);

        assertThat(report.getCompilationCount()).isEqualTo(1);
        assertThat(report.getCompiledMemberCount()).isZero();

        CompilationEntry entry = report.getMethods().get(0).getCompilationEntries().get(0);
        assertThat(entry.getNmethod()).isNull();
        assertThat(entry.getCompileId()).isNull();
        assertThat(entry.getLevel()).isNull();
        assertThat(entry.getTaskDone()).isNull();
        assertThat(entry.getTask()).isNull();
        assertThat(entry.getQueued()).isNull();
        assertThat(entry.isEmitted()).isFalse();
        assertThat(entry.isFinished()).isFalse();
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
        assertThat(method.getCompilationEntries()).extracting(CompilationEntry::getCompileId)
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

        assertThat(method.getCompilationEntries()).extracting(CompilationEntry::getCompileId)
            .containsExactly("51", "52");
        assertThat(method.lastCompilation().getCompileId())
            .isEqualTo(method.getCompilationEntries().get(1).getCompileId());
        assertThat(method.getLastCompileId()).isEqualTo("52");
        assertThat(method.getLastNmethodCompiler()).isEqualTo(Compiler.C1);
        assertThat(method.getLastQueuedMillis()).isEqualTo(120.0);
        assertThat(method.getLastCompileStartMillis()).isEqualTo(130.0);
        assertThat(method.getLastCompileEmitMillis()).isEqualTo(160.0);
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

        List<CompilationEntry> entries = report.getMethods().get(0).getCompilationEntries();
        assertThat(entries).extracting(e -> e.getNmethod().getCompilationKind())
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
        store(loop,
            null,
            null,
            null,
            tag("nmethod", "compile_id='33' compiler='c2'"));

        CompiledMethodsInfo report = extract(model);

        assertThat(report.getMethods().get(0).getCompilationEntries())
            .extracting(CompilationEntry::getLevel)
            .containsExactly(Level.LEVEL_4, Level.LEVEL_4, Level.LEVEL_4);
    }

    @Test
    void test_level_falls_back_to_task_queued_attribute() {
        JITDataModel model = new JITDataModel();
        IMetaMember loop = member(model, Probe.class);

        store(loop, tag("task_queued", "compile_id='33' level='2'"), null, null, null);
        store(loop, tag("task_queued", "compile_id='34'"), null, null, null);
        store(loop,
            null,
            task("compile_id='35' compiler='c2' method='" + Probe.class.getName() + " loop ()V'"),
            null,
            null);

        CompiledMethodsInfo report = extract(model);

        assertThat(report.getMethods().get(0).getCompilationEntries())
            .extracting(CompilationEntry::getLevel)
            .containsExactly(Level.LEVEL_2, null, null);
    }

    @Test
    void test_out_of_range_level_is_ignored() {
        JITDataModel model = new JITDataModel();
        IMetaMember loop = member(model, Probe.class);

        store(loop, tag("task_queued", "compile_id='35' level='9'"), null, null, null);

        CompiledMethodsInfo report = extract(model);

        assertThat(report.getMethods().get(0).getCompilationEntries().get(0).getLevel()).isNull();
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
        assertThat(report.getCompilers().keySet().stream().filter(Compiler.C1::equals).count()).isEqualTo(1);
        assertThat(report.getNativeBytesKnown()).isEqualTo(256L);

        CompilationEntry entry = report.getMethods().get(0).getCompilationEntries().get(0);
        assertThat(entry.getTaskDone().getNativeSize()).isEqualTo(256);
        assertThat(entry.getTask().getIicount()).isNull();
        assertThat(entry.getQueued().getStampMillis()).isNull();
        assertThat(entry.getTask().getStampMillis()).isNull();
        assertThat(entry.getNmethod().getStampMillis()).isNull();
        assertThat(entry.isEmitted()).isTrue();
        assertThat(MethodInfoMapper.INSTANCE.toTimelineEntryDto(entry).getNmethod()).isNotNull();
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

        CompilationEntry entry = extract(model).getMethods().get(0).getCompilationEntries().get(0);
        assertThat(entry.getQueued().getStampMillis()).isEqualTo(1500.0);
        assertThat(entry.getTask().getStampMillis()).isEqualTo(3000.0);
        assertThat(entry.getNmethod().getStampMillis()).isEqualTo(2500.0);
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
        assertThat(report.getFailedCount()).isZero();
        assertThat(report.getStaleCount()).isEqualTo(1);
        assertThat(report.getCompilers().keySet().stream().filter(Compiler.C1::equals).count()).isZero();
        assertThat(report.getCompilers().keySet().stream().filter(Compiler.C2::equals).count()).isEqualTo(1);
        assertThat(report.getCompilationKinds().keySet().stream().filter(CompilationKind.C2N::equals).count()).isZero();
        assertThat(report.getCompilationKinds().keySet().stream().filter(CompilationKind.OSR::equals).count()).isEqualTo(1);
        assertThat(report.getNativeBytesKnown()).isEqualTo(100);
    }

    @Test
    void test_task_only_compilation_has_no_resolvable_compiler_kind_or_level() {
        JITDataModel model = new JITDataModel();
        IMetaMember loop = member(model, Probe.class);

        store(loop,
            null,
            task("compile_id='80' compiler='c1' compile_kind='osr' level='3' osr_bci='18' method='"
                + Probe.class.getName() + " loop ()V' stamp='0.105'"),
            null,
            null);

        CompiledMethodsInfo report = extract(model);
        CompilationEntry entry = report.getMethods().get(0).getCompilationEntries().get(0);

        assertThat(entry.getNmethod()).isNull();
        assertThat(entry.getQueued()).isNull();
        assertThat(entry.getLevel()).isNull();
        assertThat(entry.getTask().getAttributes()).containsEntry("osr_bci", "18");
        assertThat(entry.getTask().getCompiler()).isEqualTo(Compiler.C1);
        assertThat(entry.getTask().getCompilationKind()).isEqualTo(CompilationKind.OSR);
        assertThat(report.getCompilers()).doesNotContainKey(Compiler.C1);
        assertThat(report.getCompilationKinds()).doesNotContainKey(CompilationKind.OSR);
        assertThat(report.getLevelsCount()).isEmpty();
    }

    @Test
    void test_explicit_nmethod_level_takes_precedence_over_task_level() {
        JITDataModel model = new JITDataModel();
        IMetaMember loop = member(model, Probe.class);

        store(loop,
            tag("task_queued", "compile_id='81' level='2'"),
            task("compile_id='81' level='3' method='" + Probe.class.getName() + " loop ()V'"),
            null,
            tag("nmethod", "compile_id='81' compiler='c2' level='4'"));

        CompilationEntry entry = extract(model).getMethods().get(0).getCompilationEntries().get(0);

        assertThat(entry.getLevel()).isEqualTo(Level.LEVEL_4);
        assertThat(entry.getQueued().getLevel()).isEqualTo(Level.LEVEL_2);
        assertThat(entry.getTask().getLevel()).isEqualTo(Level.LEVEL_3);
        assertThat(entry.getNmethod().getLevel()).isEqualTo(Level.LEVEL_4);
    }

    @Test
    void test_outcome_classification_distinguishes_failed_stale_and_unknown() {
        JITDataModel model = new JITDataModel();
        IMetaMember loop = member(model, Probe.class);

        store(loop,
            tag("task_queued", "compile_id='90'"),
            task("compile_id='90' method='" + Probe.class.getName() + " loop ()V'"),
            tag("task_done", "success='0'"),
            null);

        store(loop,
            tag("task_queued", "compile_id='91'"),
            task("compile_id='91' method='" + Probe.class.getName() + " loop ()V'",
                tag("failure", "reason='size limit exceeded'")),
            null,
            null);

        store(loop,
            tag("task_queued", "compile_id='92'"),
            task("compile_id='92' method='" + Probe.class.getName() + " loop ()V'",
                tag("failure", "reason='stale task'")),
            tag("task_done", "success='0'"),
            null);

        store(loop,
            tag("task_queued", "compile_id='93'"),
            task("compile_id='93' method='" + Probe.class.getName() + " loop ()V'"),
            tag("task_done", "nmsize='64'"),
            null);

        CompiledMethodsInfo report = extract(model);
        List<CompilationEntry> entries = report.getMethods().get(0).getCompilationEntries();

        assertThat(entries.get(0).getTaskDone().isTaskFailed()).isTrue();
        assertThat(entries.get(0).getTask().isStale()).isFalse();

        assertThat(entries.get(1).getTaskDone()).isNull();
        assertThat(entries.get(1).getTask().isStale()).isFalse();
        assertThat(entries.get(1).getTask().getFailureReason()).isEqualTo("size limit exceeded");

        assertThat(entries.get(2).getTask().isStale()).isTrue();
        assertThat(entries.get(2).getTaskDone().isTaskFailed()).isTrue();

        assertThat(entries.get(3).getTaskDone().isTaskFailed()).isFalse();
        assertThat(entries.get(3).getTask().isStale()).isFalse();
        assertThat(entries.get(3).isEmitted()).isFalse();

        assertThat(report.getFailedCount()).isEqualTo(2);
        assertThat(report.getStaleCount()).isEqualTo(1);
    }

    @Test
    void test_task_with_single_uncommon_trap_is_extracted() {
        JITDataModel model = new JITDataModel();
        IMetaMember loop = member(model, Probe.class);

        store(loop,
            tag("task_queued", "compile_id='100' stamp='0.100'"),
            task("compile_id='100' method='" + Probe.class.getName() + " loop ()V' stamp='0.105'",
                tag("uncommon_trap", "bci='10' reason='class_check' action='maybe_recompile'")),
            null,
            null);

        CompilationEntry entry = extract(model).getMethods().get(0).getCompilationEntries().get(0);

        assertThat(entry.getTask().getUncommonTraps()).hasSize(1);
        UncommonTrapInfo trap = entry.getTask().getUncommonTraps().get(0);
        assertThat(trap.bci()).isEqualTo(10);
        assertThat(trap.attributes())
            .containsEntry("bci", "10")
            .containsEntry("reason", "class_check")
            .containsEntry("action", "maybe_recompile");
    }

    @Test
    void test_task_with_multiple_uncommon_traps_are_all_extracted() {
        JITDataModel model = new JITDataModel();
        IMetaMember loop = member(model, Probe.class);

        store(loop,
            tag("task_queued", "compile_id='101' stamp='0.100'"),
            task("compile_id='101' method='" + Probe.class.getName() + " loop ()V' stamp='0.105'",
                tag("uncommon_trap", "bci='10' reason='class_check'"),
                tag("uncommon_trap", "bci='20' reason='null_check'"),
                tag("uncommon_trap", "bci='30' reason='range_check'")),
            null,
            null);

        CompilationEntry entry = extract(model).getMethods().get(0).getCompilationEntries().get(0);

        assertThat(entry.getTask().getUncommonTraps()).hasSize(3);
        assertThat(entry.getTask().getUncommonTraps()).extracting(UncommonTrapInfo::bci)
            .containsExactly(10, 20, 30);
        assertThat(entry.getTask().getUncommonTraps().get(0).attributes()).containsEntry("reason", "class_check");
        assertThat(entry.getTask().getUncommonTraps().get(1).attributes()).containsEntry("reason", "null_check");
        assertThat(entry.getTask().getUncommonTraps().get(2).attributes()).containsEntry("reason", "range_check");
    }

    @Test
    void test_nested_uncommon_traps_inside_child_tags_are_extracted() {
        JITDataModel model = new JITDataModel();
        IMetaMember loop = member(model, Probe.class);

        Tag innerTrap = tag("uncommon_trap", "bci='50' reason='nested_trap'");
        Tag wrapper = tag("some_wrapper", "");
        wrapper.addChild(innerTrap);

        store(loop,
            tag("task_queued", "compile_id='102' stamp='0.100'"),
            task("compile_id='102' method='" + Probe.class.getName() + " loop ()V' stamp='0.105'",
                tag("uncommon_trap", "bci='10' reason='direct'"),
                wrapper),
            null,
            null);

        CompilationEntry entry = extract(model).getMethods().get(0).getCompilationEntries().get(0);

        assertThat(entry.getTask().getUncommonTraps()).hasSize(2);
        assertThat(entry.getTask().getUncommonTraps()).extracting(UncommonTrapInfo::bci)
            .containsExactly(10, 50);
    }

    @Test
    void test_uncommon_trap_with_missing_bci_yields_null_bci() {
        JITDataModel model = new JITDataModel();
        IMetaMember loop = member(model, Probe.class);

        store(loop,
            tag("task_queued", "compile_id='103' stamp='0.100'"),
            task("compile_id='103' method='" + Probe.class.getName() + " loop ()V' stamp='0.105'",
                tag("uncommon_trap", "reason='no_bci'")),
            null,
            null);

        CompilationEntry entry = extract(model).getMethods().get(0).getCompilationEntries().get(0);

        assertThat(entry.getTask().getUncommonTraps()).hasSize(1);
        UncommonTrapInfo trap = entry.getTask().getUncommonTraps().get(0);
        assertThat(trap.bci()).isNull();
        assertThat(trap.attributes()).containsEntry("reason", "no_bci");
    }

    @Test
    void test_uncommon_trap_with_malformed_bci_yields_null_bci() {
        JITDataModel model = new JITDataModel();
        IMetaMember loop = member(model, Probe.class);

        store(loop,
            tag("task_queued", "compile_id='104' stamp='0.100'"),
            task("compile_id='104' method='" + Probe.class.getName() + " loop ()V' stamp='0.105'",
                tag("uncommon_trap", "bci='not_a_number' reason='bad_bci'")),
            null,
            null);

        CompilationEntry entry = extract(model).getMethods().get(0).getCompilationEntries().get(0);

        assertThat(entry.getTask().getUncommonTraps()).hasSize(1);
        UncommonTrapInfo trap = entry.getTask().getUncommonTraps().get(0);
        assertThat(trap.bci()).isNull();
        assertThat(trap.attributes())
            .containsEntry("bci", "not_a_number")
            .containsEntry("reason", "bad_bci");
    }

    @Test
    void test_task_without_uncommon_traps_yields_empty_list() {
        JITDataModel model = new JITDataModel();
        IMetaMember loop = member(model, Probe.class);

        store(loop,
            tag("task_queued", "compile_id='105' stamp='0.100'"),
            task("compile_id='105' method='" + Probe.class.getName() + " loop ()V' stamp='0.105'"),
            null,
            null);

        CompilationEntry entry = extract(model).getMethods().get(0).getCompilationEntries().get(0);

        assertThat(entry.getTask().getUncommonTraps()).isNotNull();
        assertThat(entry.getTask().getUncommonTraps()).isEmpty();
    }

    @Test
    void test_uncommon_trap_preserves_all_attributes() {
        JITDataModel model = new JITDataModel();
        IMetaMember loop = member(model, Probe.class);

        store(loop,
            tag("task_queued", "compile_id='106' stamp='0.100'"),
            task("compile_id='106' method='" + Probe.class.getName() + " loop ()V' stamp='0.105'",
                tag("uncommon_trap", "bci='42' reason='class_check' action='maybe_recompile' comment='test comment' stamp='0.106'")),
            null,
            null);

        CompilationEntry entry = extract(model).getMethods().get(0).getCompilationEntries().get(0);

        assertThat(entry.getTask().getUncommonTraps()).hasSize(1);
        UncommonTrapInfo trap = entry.getTask().getUncommonTraps().get(0);
        assertThat(trap.bci()).isEqualTo(42);
        assertThat(trap.attributes())
            .containsEntry("bci", "42")
            .containsEntry("reason", "class_check")
            .containsEntry("action", "maybe_recompile")
            .containsEntry("comment", "test comment")
            .containsEntry("stamp", "0.106");
    }

    @Test
    void handles_null_package_manager_and_null_class_locations() {
        IReadOnlyJITDataModel nullPackageManager = mock(IReadOnlyJITDataModel.class);
        when(nullPackageManager.getPackageManager()).thenReturn(null);

        assertThat(CompiledMethodsExtractor.extract(nullPackageManager, null).getMethods()).isEmpty();
    }

    @Test
    void skips_null_packages_null_classes_null_members_and_null_lists() {
        Compilation compilation = new Compilation(null, 0);
        compilation.setTagTaskQueued(tag("task_queued", "compile_id='1' stamp='0.1'"));

        IMetaMember validMember = mock(IMetaMember.class);
        when(validMember.getMemberName()).thenReturn("ok");
        when(validMember.getCompilations()).thenReturn(List.of(compilation));

        IMetaMember nullCompilationsMember = mock(IMetaMember.class);
        when(nullCompilationsMember.getCompilations()).thenReturn(null);

        MetaClass validClass = mock(MetaClass.class);
        when(validClass.getMetaMembers()).thenReturn(Arrays.asList(null, nullCompilationsMember, validMember));

        MetaClass nullMembersClass = mock(MetaClass.class);
        when(nullMembersClass.getMetaMembers()).thenReturn(null);

        MetaPackage nullListsPackage = mock(MetaPackage.class);
        when(nullListsPackage.getPackageClasses()).thenReturn(null);
        when(nullListsPackage.getChildPackages()).thenReturn(null);

        MetaPackage root = mock(MetaPackage.class);
        when(root.getPackageClasses()).thenReturn(Arrays.asList(null, nullMembersClass, validClass));
        when(root.getChildPackages()).thenReturn(Arrays.asList(null, nullListsPackage));

        PackageManager manager = mock(PackageManager.class);
        when(manager.getRootPackages()).thenReturn(Arrays.asList(null, root));

        IReadOnlyJITDataModel model = mock(IReadOnlyJITDataModel.class);
        when(model.getPackageManager()).thenReturn(manager);

        CompiledMethodsInfo info = CompiledMethodsExtractor.extract(model, null);

        assertThat(info.getMethods()).hasSize(1);
        assertThat(info.getMethods().get(0).getMemberName()).isEqualTo("ok");
        assertThat(info.getMethods().get(0).getClassSignature()).isNull();

        PackageManager nullRootsManager = mock(PackageManager.class);
        when(nullRootsManager.getRootPackages()).thenReturn(null);
        when(model.getPackageManager()).thenReturn(nullRootsManager);

        assertThat(CompiledMethodsExtractor.extract(model, List.of()).getMethods()).isEmpty();
    }

    @Test
    void handles_null_and_throwing_declaring_class_when_resolving_class_signature() {
        Compilation compilation = new Compilation(null, 0);
        compilation.setTagTaskQueued(tag("task_queued", "compile_id='1' stamp='0.1'"));

        IMetaMember nullMetaClass = mock(IMetaMember.class);
        when(nullMetaClass.getMemberName()).thenReturn("noClass");
        when(nullMetaClass.getMetaClass()).thenReturn(null);
        when(nullMetaClass.getCompilations()).thenReturn(List.of(compilation));

        IMetaMember throwingMetaClass = mock(IMetaMember.class);
        when(throwingMetaClass.getMemberName()).thenReturn("broken");
        when(throwingMetaClass.getMetaClass()).thenThrow(new RuntimeException("metadata only"));
        when(throwingMetaClass.getCompilations()).thenReturn(List.of(compilation));

        MetaClass holder = mock(MetaClass.class);
        when(holder.getMetaMembers()).thenReturn(List.of(nullMetaClass, throwingMetaClass));

        MetaPackage root = mock(MetaPackage.class);
        when(root.getPackageClasses()).thenReturn(List.of(holder));
        when(root.getChildPackages()).thenReturn(List.of());

        PackageManager manager = mock(PackageManager.class);
        when(manager.getRootPackages()).thenReturn(List.of(root));

        IReadOnlyJITDataModel model = mock(IReadOnlyJITDataModel.class);
        when(model.getPackageManager()).thenReturn(manager);

        CompiledMethodsInfo info = CompiledMethodsExtractor.extract(model, List.of("/classes"));

        assertThat(info.getMethods()).hasSize(2);
        assertThat(info.getMethods()).allSatisfy(method -> {
            assertThat(method.getClassSignature()).isNull();
            assertThat(method.getBytecodeInstructionCount()).isNull();
        });
    }

    @Test
    void resolves_member_bytecode_and_handles_null_or_failing_loader() {
        JITDataModel model = new JITDataModel();
        IMetaMember loop = member(model, Probe.class);
        store(loop, tag("task_queued", "compile_id='200' stamp='0.1'"), null, null, null);

        MemberBytecode memberBytecode = mock(MemberBytecode.class);
        when(memberBytecode.getInstructions()).thenReturn(List.of(mock(BytecodeInstruction.class)));
        when(memberBytecode.size()).thenReturn(5);

        ClassBC classBytecode = mock(ClassBC.class);
        when(classBytecode.getMemberBytecode(loop)).thenReturn(memberBytecode);

        try (MockedStatic<BytecodeLoader> loader = mockStatic(BytecodeLoader.class)) {
            loader.when(() -> BytecodeLoader.fetchBytecodeForClass(anyList(), anyString(), anyBoolean()))
                .thenReturn(classBytecode);
            CompiledMethodInfo resolved = CompiledMethodsExtractor.extract(model, List.of("/classes")).getMethods().get(0);
            assertThat(resolved.getBytecodeInstructionCount()).isEqualTo(1);
            assertThat(resolved.getBytecodeSizeBytes()).isEqualTo(5);

            loader.when(() -> BytecodeLoader.fetchBytecodeForClass(anyList(), anyString(), anyBoolean()))
                .thenReturn(null);
            CompiledMethodInfo missing = CompiledMethodsExtractor.extract(model, List.of("/classes")).getMethods().get(0);
            assertThat(missing.getBytecodeInstructionCount()).isNull();
            assertThat(missing.getBytecodeSizeBytes()).isNull();

            loader.when(() -> BytecodeLoader.fetchBytecodeForClass(anyList(), anyString(), anyBoolean()))
                .thenThrow(new RuntimeException("boom"));
            CompiledMethodInfo failed = CompiledMethodsExtractor.extract(model, List.of("/classes")).getMethods().get(0);
            assertThat(failed.getBytecodeInstructionCount()).isNull();
            assertThat(failed.getBytecodeSizeBytes()).isNull();
        }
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

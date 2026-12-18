package com.observe.domain.analysis.model.methods;

import com.observe.domain.compiled_methods.model.CompilationEntry;
import com.observe.domain.compiled_methods.model.CompilationEntry.NmethodInfo;
import com.observe.domain.compiled_methods.model.CompilationEntry.QueuedInfo;
import com.observe.domain.compiled_methods.model.CompilationEntry.TaskDoneInfo;
import com.observe.domain.compiled_methods.model.CompilationEntry.TaskInfo;
import com.observe.domain.compiled_methods.model.CompilationKind;
import com.observe.domain.compiled_methods.model.Compiler;
import com.observe.domain.compiled_methods.model.Level;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;

import static com.chrisnewland.jitwatch.core.JITWatchConstants.S_REASON_STALE_TASK;
import static org.assertj.core.api.Assertions.assertThat;

class CompilationEntryTest {

    @Nested
    @DisplayName("getCompilationKind")
    class GetCompilationKind {

        @ParameterizedTest
        @EnumSource(CompilationKind.class)
        void nmethod_kind_is_returned_verbatim(CompilationKind kind) {
            CompilationEntry entry = CompilationEntry.builder()
                .nmethod(NmethodInfo.builder().compilationKind(kind).build())
                .build();

            assertThat(entry.getNmethod().getCompilationKind()).isEqualTo(kind);
        }

        @Test
        void task_kind_is_ignored_in_favor_of_nmethod() {
            CompilationEntry entry = CompilationEntry.builder()
                .task(TaskInfo.builder().compilationKind(CompilationKind.OSR).build())
                .nmethod(NmethodInfo.builder().compilationKind(CompilationKind.C2N).build())
                .build();

            assertThat(entry.getNmethod().getCompilationKind()).isEqualTo(CompilationKind.C2N);
        }

        @Test
        void null_without_nmethod_stage_even_when_task_has_a_kind() {
            CompilationEntry entry = CompilationEntry.builder()
                .task(TaskInfo.builder().compilationKind(CompilationKind.OSR).build())
                .build();

            assertThat(entry.getNmethod()).isNull();
        }

        @Test
        void null_when_nmethod_stage_is_present_but_empty() {
            CompilationEntry entry = CompilationEntry.builder()
                .task(TaskInfo.builder().compilationKind(CompilationKind.OSR).build())
                .nmethod(NmethodInfo.builder().build())
                .build();

            assertThat(entry.getNmethod().getCompilationKind()).isNull();
        }
    }

    @Nested
    @DisplayName("isOsr / isC2n")
    class KindFlags {

        @Test
        void osr_nmethod_is_osr() {
            CompilationEntry entry = CompilationEntry.builder()
                .nmethod(NmethodInfo.builder().compilationKind(CompilationKind.OSR).build())
                .build();

            assertThat(entry.getNmethod().isOsr()).isTrue();
            assertThat(entry.getNmethod().isC2n()).isFalse();
        }

        @Test
        void c2n_nmethod_is_c2n() {
            CompilationEntry entry = CompilationEntry.builder()
                .nmethod(NmethodInfo.builder().compilationKind(CompilationKind.C2N).build())
                .build();

            assertThat(entry.getNmethod().isC2n()).isTrue();
            assertThat(entry.getNmethod().isOsr()).isFalse();
        }

        @Test
        void task_only_osr_is_not_osr() {
            CompilationEntry entry = CompilationEntry.builder()
                .task(TaskInfo.builder().compilationKind(CompilationKind.OSR).build())
                .build();

            assertThat(entry.getNmethod()).isNull();
        }

        @Test
        void other_kinds_are_neither() {
            CompilationEntry entry = CompilationEntry.builder()
                .nmethod(NmethodInfo.builder().compilationKind(CompilationKind.AOT).build())
                .build();

            assertThat(entry.getNmethod().isOsr()).isFalse();
            assertThat(entry.getNmethod().isC2n()).isFalse();
        }

        @Test
        void empty_entry_is_neither() {
            CompilationEntry entry = CompilationEntry.builder().build();

            assertThat(entry.getNmethod()).isNull();
        }
    }

    @Nested
    @DisplayName("isTaskFailed")
    class IsTaskFailed {

        @ParameterizedTest(name = "success={0} -> taskFailed={1}")
        @CsvSource(value = {"NULL, false", "true, false", "false, true"}, nullValues = "NULL")
        void derived_from_task_done_success(Boolean success, boolean expected) {
            CompilationEntry entry = CompilationEntry.builder()
                .taskDone(TaskDoneInfo.builder().success(success).build())
                .build();

            assertThat(entry.getTaskDone().isTaskFailed()).isEqualTo(expected);
        }

        @Test
        void null_when_task_done_stage_is_absent() {
            CompilationEntry entry = CompilationEntry.builder()
                .task(TaskInfo.builder().compiler(com.observe.domain.compiled_methods.model.Compiler.C2).build())
                .build();

            assertThat(entry.getTaskDone()).isNull();
        }
    }

    @Nested
    @DisplayName("isStale")
    class IsStale {

        @Test
        void true_for_the_jitwatch_stale_reason() {
            CompilationEntry entry = CompilationEntry.builder()
                .task(TaskInfo.builder().failureReason(S_REASON_STALE_TASK).build())
                .build();

            assertThat(entry.getTask().isStale()).isTrue();
        }

        @ParameterizedTest
        @ValueSource(strings = {"", "compilation failed"})
        void false_for_any_other_reason(String reason) {
            CompilationEntry entry = CompilationEntry.builder()
                .task(TaskInfo.builder().failureReason(reason).build())
                .build();

            assertThat(entry.getTask().isStale()).isFalse();
        }

        @Test
        void null_when_task_stage_is_absent() {
            CompilationEntry entry = CompilationEntry.builder()
                .taskDone(TaskDoneInfo.builder().success(false).build())
                .build();

            assertThat(entry.getTask()).isNull();
        }
    }

    @Nested
    @DisplayName("isEmitted / isFinished")
    class EmittedAndFinished {

        @Test
        void empty_entry_is_neither() {
            CompilationEntry entry = CompilationEntry.builder().build();

            assertThat(entry.isEmitted()).isFalse();
            assertThat(entry.isFinished()).isFalse();
        }

        @Test
        void nmethod_presence_means_emitted() {
            CompilationEntry entry = CompilationEntry.builder()
                .nmethod(NmethodInfo.builder().build())
                .build();

            assertThat(entry.isEmitted()).isTrue();
        }

        @Test
        void task_done_presence_means_finished() {
            CompilationEntry entry = CompilationEntry.builder()
                .taskDone(TaskDoneInfo.builder().build())
                .build();

            assertThat(entry.isFinished()).isTrue();
        }

        @Test
        void finished_without_nmethod_is_not_emitted() {
            CompilationEntry entry = CompilationEntry.builder()
                .taskDone(TaskDoneInfo.builder().success(true).build())
                .build();

            assertThat(entry.isFinished()).isTrue();
            assertThat(entry.isEmitted()).isFalse();
        }
    }

    @Nested
    @DisplayName("getLevel")
    class GetLevel {

        @Test
        void nmethod_level_is_returned_when_present() {
            CompilationEntry entry = CompilationEntry.builder()
                .nmethod(NmethodInfo.builder().level(Level.LEVEL_3).build())
                .build();

            assertThat(entry.getLevel()).isEqualTo(Level.LEVEL_3);
        }

        @Test
        void nmethod_level_wins_over_queued_level() {
            CompilationEntry entry = CompilationEntry.builder()
                .queued(QueuedInfo.builder().level(Level.LEVEL_1).build())
                .nmethod(NmethodInfo.builder().level(Level.LEVEL_4).build())
                .build();

            assertThat(entry.getLevel()).isEqualTo(Level.LEVEL_4);
        }

        @Test
        void queued_level_is_used_when_nmethod_has_no_level() {
            CompilationEntry entry = CompilationEntry.builder()
                .queued(QueuedInfo.builder().level(Level.LEVEL_2).build())
                .nmethod(NmethodInfo.builder().build())
                .build();

            assertThat(entry.getLevel()).isNull();
        }

        @Test
        void queued_level_is_used_when_nmethod_stage_is_absent() {
            CompilationEntry entry = CompilationEntry.builder()
                .queued(QueuedInfo.builder().level(Level.LEVEL_2).build())
                .build();

            assertThat(entry.getLevel()).isEqualTo(Level.LEVEL_2);
        }

        @Test
        void falls_back_to_level_4_for_c2_without_explicit_level() {
            CompilationEntry entry = CompilationEntry.builder()
                .nmethod(NmethodInfo.builder().compiler(com.observe.domain.compiled_methods.model.Compiler.C2).build())
                .build();

            assertThat(entry.getLevel()).isEqualTo(Level.LEVEL_4);
        }

        @Test
        void c1_without_explicit_level_resolves_to_null() {
            CompilationEntry entry = CompilationEntry.builder()
                .nmethod(NmethodInfo.builder().compiler(Compiler.C1).build())
                .build();

            assertThat(entry.getLevel()).isNull();
        }

        @Test
        void task_level_is_ignored() {
            CompilationEntry entry = CompilationEntry.builder()
                .task(TaskInfo.builder().level(Level.LEVEL_2).build())
                .build();

            assertThat(entry.getLevel()).isNull();
        }
    }

    @Nested
    @DisplayName("getIicount")
    class GetIicount {

        @Test
        void returns_task_iicount_when_present() {
            CompilationEntry entry = CompilationEntry.builder()
                .task(TaskInfo.builder().iicount(20_000L).build())
                .build();

            assertThat(entry.getTask().getIicount()).isEqualTo(20_000L);
        }

        @Test
        void null_when_task_stage_has_no_iicount() {
            CompilationEntry entry = CompilationEntry.builder()
                .task(TaskInfo.builder().build())
                .build();

            assertThat(entry.getTask().getIicount()).isNull();
        }

        @Test
        void reads_from_task_not_from_queued() {
            CompilationEntry entry = CompilationEntry.builder()
                .queued(QueuedInfo.builder().iicount(10_000L).build())
                .build();

            assertThat(entry.getTask()).isNull();
        }
    }

    @Nested
    @DisplayName("getNativeSize")
    class GetNativeSize {

        @Test
        void returns_task_done_native_size_when_present() {
            CompilationEntry entry = CompilationEntry.builder()
                .taskDone(TaskDoneInfo.builder().nativeSize(4096L).build())
                .build();

            assertThat(entry.getTaskDone().getNativeSize()).isEqualTo(4096L);
        }

        @Test
        void null_when_task_done_stage_has_no_native_size() {
            CompilationEntry entry = CompilationEntry.builder()
                .taskDone(TaskDoneInfo.builder().build())
                .build();

            assertThat(entry.getTaskDone().getNativeSize()).isNull();
        }

        @Test
        void null_when_task_done_stage_is_absent() {
            CompilationEntry entry = CompilationEntry.builder()
                .nmethod(NmethodInfo.builder().build())
                .build();

            assertThat(entry.getTaskDone()).isNull();
        }
    }

    @Nested
    @DisplayName("getQueuedSeconds")
    class GetQueuedSeconds {

        @Test
        void returns_queued_stamp_when_present() {
            CompilationEntry entry = CompilationEntry.builder()
                .queued(QueuedInfo.builder().stampSeconds(1.2).build())
                .build();

            assertThat(entry.getQueued().getStampSeconds()).isEqualTo(1.2);
        }

        @Test
        void null_when_queued_stage_has_no_stamp() {
            CompilationEntry entry = CompilationEntry.builder()
                .queued(QueuedInfo.builder().build())
                .build();

            assertThat(entry.getQueued().getStampSeconds()).isNull();
        }

        @Test
        void null_when_queued_stage_is_absent() {
            CompilationEntry entry = CompilationEntry.builder()
                .task(TaskInfo.builder().stampSeconds(2.0).build())
                .build();

            assertThat(entry.getQueued()).isNull();
        }
    }

    @Nested
    @DisplayName("getStartSeconds")
    class GetStartSeconds {

        @Test
        void returns_task_stamp_when_present() {
            CompilationEntry entry = CompilationEntry.builder()
                .task(TaskInfo.builder().stampSeconds(1.3).build())
                .build();

            assertThat(entry.getTask().getStampSeconds()).isEqualTo(1.3);
        }

        @Test
        void null_when_task_stage_has_no_stamp() {
            CompilationEntry entry = CompilationEntry.builder()
                .task(TaskInfo.builder().build())
                .build();

            assertThat(entry.getTask().getStampSeconds()).isNull();
        }

        @Test
        void null_when_task_stage_is_absent() {
            CompilationEntry entry = CompilationEntry.builder()
                .queued(QueuedInfo.builder().stampSeconds(1.0).build())
                .build();

            assertThat(entry.getTask()).isNull();
        }
    }

    @Nested
    @DisplayName("getEmitSeconds")
    class GetEmitSeconds {

        @Test
        void returns_nmethod_stamp_when_present() {
            CompilationEntry entry = CompilationEntry.builder()
                .nmethod(NmethodInfo.builder().stampSeconds(1.4).build())
                .build();

            assertThat(entry.getNmethod().getStampSeconds()).isEqualTo(1.4);
        }

        @Test
        void null_when_nmethod_stage_has_no_stamp() {
            CompilationEntry entry = CompilationEntry.builder()
                .nmethod(NmethodInfo.builder().build())
                .build();

            assertThat(entry.getNmethod().getStampSeconds()).isNull();
        }

        @Test
        void null_when_nmethod_stage_is_absent() {
            CompilationEntry entry = CompilationEntry.builder()
                .task(TaskInfo.builder().stampSeconds(1.1).build())
                .build();

            assertThat(entry.getNmethod()).isNull();
        }
    }
}
package com.observe.domain.analysis.model.methods;

import com.observe.domain.analysis.model.methods.CompilationEntry.NmethodInfo;
import com.observe.domain.analysis.model.methods.CompilationEntry.TaskDoneInfo;
import com.observe.domain.analysis.model.methods.CompilationEntry.TaskInfo;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class CompilationEntryTest {

    private static CompilationEntry withKinds(CompilationKind taskKind, CompilationKind nmethodKind) {
        return CompilationEntry.builder()
            .task(TaskInfo.builder().compilationKind(taskKind).build())
            .nmethod(NmethodInfo.builder().compilationKind(nmethodKind).build())
            .build();
    }

    @Test
    void recognized_task_kind_takes_precedence_over_nmethod() {
        CompilationEntry entry = withKinds(CompilationKind.OSR, CompilationKind.C2N);

        assertThat(entry.getCompilationKind()).isEqualTo(CompilationKind.OSR);
        assertThat(entry.getTask().getCompilationKind()).isEqualTo(CompilationKind.OSR);
        assertThat(entry.getNmethod().getCompilationKind()).isEqualTo(CompilationKind.C2N);
    }

    @Test
    void unknown_task_kind_falls_back_to_recognized_nmethod_kind() {
        CompilationEntry entry = withKinds(CompilationKind.UNKNOWN, CompilationKind.C2N);

        assertThat(entry.getCompilationKind()).isEqualTo(CompilationKind.C2N);
        assertThat(entry.getTask().getCompilationKind()).isEqualTo(CompilationKind.UNKNOWN);
        assertThat(entry.getNmethod().getCompilationKind()).isEqualTo(CompilationKind.C2N);
    }

    @Test
    void absent_task_kind_falls_back_to_recognized_nmethod_kind() {
        CompilationEntry entry = withKinds(null, CompilationKind.OSR);

        assertThat(entry.getCompilationKind()).isEqualTo(CompilationKind.OSR);
        assertThat(entry.getTask().getCompilationKind()).isNull();
    }

    @Test
    void unknown_kinds_on_both_stages_resolve_to_unknown() {
        assertThat(withKinds(CompilationKind.UNKNOWN, CompilationKind.UNKNOWN).getCompilationKind())
            .isEqualTo(CompilationKind.UNKNOWN);
    }

    @Test
    void unknown_task_kind_without_nmethod_kind_resolves_to_unknown() {
        CompilationEntry entry = withKinds(CompilationKind.UNKNOWN, null);

        assertThat(entry.getCompilationKind()).isEqualTo(CompilationKind.UNKNOWN);
        assertThat(entry.getNmethod().getCompilationKind()).isNull();
    }

    @Test
    void absent_kinds_on_both_stages_resolve_to_null() {
        assertThat(withKinds(null, null).getCompilationKind()).isNull();
    }

    @Test
    void stale_attempt_is_not_failed() {
        CompilationEntry entry = CompilationEntry.builder()
            .taskDone(TaskDoneInfo.builder().success(false).build())
            .task(TaskInfo.builder().failureReason("stale task").build())
            .build();

        assertThat(entry.isStale()).isTrue();
        assertThat(entry.isTaskFailed()).isFalse();
    }
}

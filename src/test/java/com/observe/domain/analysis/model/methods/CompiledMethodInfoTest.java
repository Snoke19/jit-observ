package com.observe.domain.analysis.model.methods;

import com.observe.domain.compiled_methods.model.*;
import com.observe.domain.compiled_methods.model.Compiler;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static com.chrisnewland.jitwatch.core.JITWatchConstants.S_REASON_STALE_TASK;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class CompiledMethodInfoTest {

    @Nested
    @DisplayName("lastCompilation")
    class LastCompilation {

        @Test
        void returns_the_last_attempt_in_log_order() {
            CompiledMethodInfo method = CompiledMethodInfo.builder().memberName("run").build();
            CompilationEntry first = emitted("1");
            CompilationEntry last = emitted("2");

            method.addCompilation(first);
            method.addCompilation(last);

            assertThat(method.lastCompilation().getCompileId()).isEqualTo("2");
            assertThat(method.getLastCompileId()).isEqualTo("2");
        }

        @Test
        void skips_trailing_null_entries() {
            CompilationEntry entry = emitted("1");
            CompiledMethodInfo method = CompiledMethodInfo.builder()
                .compilations(CompiledMethodJson.writeCompilations(new ArrayList<>(Arrays.asList(entry, null))))
                .build();

            assertThat(method.lastCompilation().getCompileId()).isEqualTo(entry.getCompileId());
        }

        @Test
        void empty_history_has_no_last_attempt_or_derived_values() {
            CompiledMethodInfo method = CompiledMethodInfo.builder().memberName("run").build();

            assertThat(method.lastCompilation()).isNull();
            assertThat(method.getLastCompileId()).isNull();
            assertThat(method.getLastNmethodCompiler()).isNull();
            assertThat(method.getLastCompilationKind()).isNull();
            assertThat(method.getLastLevel()).isNull();
            assertThat(method.getLastiicount()).isNull();
            assertThat(method.getLastFailureReason()).isNull();
            assertThat(method.getLastNativeSize()).isNull();
            assertThat(method.getLastQueuedSeconds()).isNull();
            assertThat(method.getLastCompileStartSeconds()).isNull();
            assertThat(method.getLastCompileEmitSeconds()).isNull();
            assertThat(method.getLastStale()).isFalse();
        }

        @Test
        void timestamps_delegate_to_the_last_attempt() {
            CompiledMethodInfo method = CompiledMethodInfo.builder().build();
            method.addCompilation(CompilationEntry.builder()
                .compileId("1")
                .queued(CompilationEntry.QueuedInfo.builder().stampSeconds(1.0).build())
                .task(CompilationEntry.TaskInfo.builder().stampSeconds(2.0).build())
                .nmethod(CompilationEntry.NmethodInfo.builder().stampSeconds(3.0).build())
                .build());
            method.addCompilation(CompilationEntry.builder()
                .compileId("2")
                .queued(CompilationEntry.QueuedInfo.builder().stampSeconds(4.0).build())
                .task(CompilationEntry.TaskInfo.builder().stampSeconds(5.0).build())
                .nmethod(CompilationEntry.NmethodInfo.builder().stampSeconds(6.0).build())
                .build());

            assertThat(method.getLastQueuedSeconds()).isEqualTo(4.0);
            assertThat(method.getLastCompileStartSeconds()).isEqualTo(5.0);
            assertThat(method.getLastCompileEmitSeconds()).isEqualTo(6.0);
        }
    }

    @Nested
    @DisplayName("addCompilation")
    class AddCompilation {

        @Test
        void ignores_null() {
            CompiledMethodInfo method = CompiledMethodInfo.builder().build();

            method.addCompilation(null);

            assertThat(method.getCompilationEntries()).isEmpty();
            assertThat(method.getCompilerCountsSum()).isZero();
            assertThat(method.isEmitted()).isFalse();
        }

        @Test
        void appends_in_call_order() {
            CompiledMethodInfo method = CompiledMethodInfo.builder().build();
            CompilationEntry first = emitted("1");
            CompilationEntry second = emitted("2");

            method.addCompilation(first);
            method.addCompilation(second);

            assertThat(method.getCompilationEntries())
                .extracting(CompilationEntry::getCompileId)
                .containsExactly("1", "2");
        }

        @Test
        void counts_only_emitted_compilations() {
            CompiledMethodInfo method = CompiledMethodInfo.builder().build();

            method.addCompilation(queuedOnlyWith1Id());

            assertThat(method.getEmittedCount()).isZero();
            assertThat(method.isEmitted()).isFalse();

            method.addCompilation(emitted("2"));

            assertThat(method.getEmittedCount()).isEqualTo(1);
            assertThat(method.isEmitted()).isTrue();
            assertThat(method.getCompilationEntries()).hasSize(2);
            assertThat(method.getCompilerCountsSum()).isEqualTo(2);
        }
    }

    @Nested
    @DisplayName("getCompilations")
    class Compilations {

        @Test
        void view_is_unmodifiable() {
            CompiledMethodInfo method = CompiledMethodInfo.builder().build();
            List<CompilationEntry> view = method.getCompilationEntries();

            assertThatThrownBy(() -> view.add(emitted("1")))
                .isInstanceOf(UnsupportedOperationException.class);
        }

        @Test
        void view_is_a_snapshot() {
            CompiledMethodInfo method = CompiledMethodInfo.builder().build();
            List<CompilationEntry> view = method.getCompilationEntries();

            method.addCompilation(emitted("1"));

            assertThat(view).isEmpty();
            assertThat(method.getCompilationEntries()).hasSize(1);
        }
    }

    @Nested
    @DisplayName("builder-supplied compilations json")
    class BuilderSuppliedCompilations {

        @Test
        void emitted_count_is_derived_from_the_supplied_json() {
            CompiledMethodInfo method = CompiledMethodInfo.builder()
                .compilations(CompiledMethodJson.writeCompilations(new ArrayList<>(List.of(emitted("1")))))
                .build();

            assertThat(method.getCompilationEntries()).hasSize(1);
            assertThat(method.getEmittedCount()).isEqualTo(1);
            assertThat(method.isEmitted()).isTrue();
        }

        @Test
        void add_compilation_appends_to_the_supplied_json() {
            CompiledMethodInfo method = CompiledMethodInfo.builder()
                .compilations(CompiledMethodJson.writeCompilations(List.of(emitted("1"))))
                .build();

            method.addCompilation(emitted("2"));

            assertThat(method.getCompilationEntries())
                .extracting(CompilationEntry::getCompileId)
                .containsExactly("1", "2");
        }
    }

    @Nested
    @DisplayName("last-attempt-wins semantics")
    class LastAttemptWins {

        @Test
        void last_failure_reason_wins_over_earlier_attempts() {
            CompiledMethodInfo method = CompiledMethodInfo.builder().build();
            method.addCompilation(CompilationEntry.builder()
                .task(CompilationEntry.TaskInfo.builder().failureReason("earlier").build())
                .build());
            method.addCompilation(CompilationEntry.builder()
                .task(CompilationEntry.TaskInfo.builder().failureReason("latest").build())
                .build());

            assertThat(method.getLastFailureReason()).isEqualTo("latest");
        }

        @Test
        void task_compiler_is_ignored_when_there_is_no_nmethod() {
            CompiledMethodInfo method = CompiledMethodInfo.builder().build();
            method.addCompilation(CompilationEntry.builder()
                .task(CompilationEntry.TaskInfo.builder().compiler(com.observe.domain.compiled_methods.model.Compiler.C2).build())
                .build());

            assertThat(method.getLastNmethodCompiler()).isNull();
        }

        @Test
        void last_compiler_wins_over_earlier_attempts() {
            CompiledMethodInfo method = CompiledMethodInfo.builder().build();
            method.addCompilation(CompilationEntry.builder()
                .nmethod(CompilationEntry.NmethodInfo.builder().compiler(com.observe.domain.compiled_methods.model.Compiler.C1).build())
                .build());
            method.addCompilation(CompilationEntry.builder()
                .nmethod(CompilationEntry.NmethodInfo.builder().compiler(com.observe.domain.compiled_methods.model.Compiler.C2).build())
                .build());

            assertThat(method.getLastNmethodCompiler()).isEqualTo(com.observe.domain.compiled_methods.model.Compiler.C2);
        }

        @Test
        void false_when_last_attempt_has_a_different_failure_reason() {
            CompiledMethodInfo method = CompiledMethodInfo.builder().build();
            method.addCompilation(CompilationEntry.builder()
                .task(CompilationEntry.TaskInfo.builder().failureReason("compilation failed").build())
                .build());

            assertThat(method.getLastStale()).isFalse();
        }

        @Test
        void last_staleness_wins_over_earlier_attempts() {
            CompiledMethodInfo method = CompiledMethodInfo.builder().build();
            method.addCompilation(emitted("1"));
            method.addCompilation(CompilationEntry.builder()
                .task(CompilationEntry.TaskInfo.builder().failureReason(S_REASON_STALE_TASK).build())
                .build());

            assertThat(method.getLastStale()).isTrue();
        }
    }

    @Nested
    @DisplayName("lastCompilation — branch coverage")
    class LastCompilationBranches {

        @Test
        void empty_list_returns_null() {
            CompiledMethodInfo method = CompiledMethodInfo.builder().build();

            assertThat(method.lastCompilation()).isNull();
        }

        @Test
        void last_element_non_null_returns_on_first_iteration() {
            CompilationEntry entry = emitted("1");
            CompiledMethodInfo method = CompiledMethodInfo.builder()
                .compilations(CompiledMethodJson.writeCompilations(new ArrayList<>(List.of(entry))))
                .build();

            assertThat(method.lastCompilation().getCompileId()).isEqualTo(entry.getCompileId());
        }

        @Test
        void trailing_nulls_are_skipped_until_a_non_null_entry_is_found() {
            CompilationEntry entry = emitted("1");
            CompiledMethodInfo method = CompiledMethodInfo.builder()
                .compilations(CompiledMethodJson.writeCompilations(new ArrayList<>(Arrays.asList(entry, null, null))))
                .build();

            assertThat(method.lastCompilation().getCompileId()).isEqualTo(entry.getCompileId());
        }

        @Test
        void all_entries_null_falls_through_the_loop_to_null() {
            CompiledMethodInfo method = CompiledMethodInfo.builder()
                .compilations(CompiledMethodJson.writeCompilations(new ArrayList<>(Arrays.asList(null, null, null))))
                .build();

            assertThat(method.lastCompilation()).isNull();
        }
    }

    @Nested
    @DisplayName("getCompilerCounts")
    class GetCompilerCounts {

        @Test
        void empty_history_returns_empty_list() {
            CompiledMethodInfo method = CompiledMethodInfo.builder().build();

            assertThat(method.getCompilerCounts()).isEmpty();
        }

        @Test
        void null_entries_are_filtered_out() {
            CompiledMethodInfo method = CompiledMethodInfo.builder()
                .compilations(CompiledMethodJson.writeCompilations(new ArrayList<>(Arrays.asList(null, emitted("1"), null))))
                .build();

            assertThat(method.getCompilerCounts()).hasSize(1);
        }

        @Test
        void all_null_entries_produce_an_empty_list() {
            CompiledMethodInfo method = CompiledMethodInfo.builder()
                .compilations(CompiledMethodJson.writeCompilations(new ArrayList<>(Arrays.asList(null, null))))
                .build();

            assertThat(method.getCompilerCounts()).isEmpty();
        }

        @Test
        void maps_compiler_and_compilation_kind_from_each_entry() {
            CompilationEntry entry = CompilationEntry.builder()
                .compileId("1")
                .nmethod(CompilationEntry.NmethodInfo.builder()
                    .compiler(com.observe.domain.compiled_methods.model.Compiler.C2)
                    .compilationKind(CompilationKind.OSR)
                    .build())
                .build();
            CompiledMethodInfo method = CompiledMethodInfo.builder()
                .compilations(CompiledMethodJson.writeCompilations(new ArrayList<>(List.of(entry))))
                .build();

            CompilerCompilationCount result = method.getCompilerCounts().get(0);

            assertThat(result.compiler()).isEqualTo(entry.getNmethod().getCompiler());
            assertThat(result.compilationKind()).isEqualTo(entry.getNmethod().getCompilationKind());
        }

        @Test
        void preserves_insertion_order() {
            CompilationEntry first = emitted("1");
            CompilationEntry second = emitted("2");
            CompiledMethodInfo method = CompiledMethodInfo.builder()
                .compilations(CompiledMethodJson.writeCompilations(new ArrayList<>(List.of(first, second))))
                .build();

            List<CompilerCompilationCount> result = method.getCompilerCounts();

            assertThat(result.get(0).compiler()).isEqualTo(first.getNmethod().getCompiler());
            assertThat(result.get(1).compiler()).isEqualTo(second.getNmethod().getCompiler());
        }

        @Test
        void duplicate_equivalent_entries_are_not_deduplicated() {
            CompilationEntry first = CompilationEntry.builder()
                .nmethod(CompilationEntry.NmethodInfo.builder().compiler(com.observe.domain.compiled_methods.model.Compiler.C1).build())
                .build();
            CompilationEntry second = CompilationEntry.builder()
                .nmethod(CompilationEntry.NmethodInfo.builder().compiler(Compiler.C1).build())
                .build();
            CompiledMethodInfo method = CompiledMethodInfo.builder()
                .compilations(CompiledMethodJson.writeCompilations(new ArrayList<>(List.of(first, second))))
                .build();

            assertThat(method.getCompilerCounts()).hasSize(2);
        }
    }

    private static CompilationEntry emitted(String compileId) {
        return CompilationEntry.builder()
            .compileId(compileId)
            .nmethod(CompilationEntry.NmethodInfo.builder().build())
            .build();
    }

    private static CompilationEntry queuedOnlyWith1Id() {
        return CompilationEntry.builder()
            .compileId("1")
            .queued(CompilationEntry.QueuedInfo.builder().stampSeconds(1.0).build())
            .build();
    }
}
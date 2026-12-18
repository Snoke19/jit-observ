package com.observe.domain.analysis.model.methods;

import com.observe.domain.compiled_methods.model.*;
import com.observe.domain.compiled_methods.model.Compiler;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Comparator;
import java.util.List;

import static com.chrisnewland.jitwatch.core.JITWatchConstants.S_REASON_STALE_TASK;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class CompiledMethodsInfoTest {

    @Nested
    @DisplayName("of")
    class Of {

        @Test
        void throws_on_null_list() {
            assertThatThrownBy(() -> CompiledMethodsInfo.of(null))
                .isInstanceOf(NullPointerException.class);
        }

        @Test
        void builds_a_view_containing_the_given_methods() {
            CompiledMethodInfo first = method("a");
            CompiledMethodInfo second = method("b");

            CompiledMethodsInfo info = CompiledMethodsInfo.of(List.of(first, second));

            assertThat(info.getMethods()).containsExactly(first, second);
        }

        @Test
        void filters_out_null_methods() {
            CompiledMethodInfo real = method("a");

            CompiledMethodsInfo info = CompiledMethodsInfo.of(Arrays.asList(null, real, null));

            assertThat(info.getMethods()).containsExactly(real);
        }

        @Test
        void empty_list_produces_an_empty_view() {
            CompiledMethodsInfo info = CompiledMethodsInfo.of(List.of());

            assertThat(info.getMethods()).isEmpty();
        }
    }

    @Nested
    @DisplayName("getMethods")
    class GetMethods {

        @Test
        void view_is_unmodifiable() {
            CompiledMethodsInfo info = new CompiledMethodsInfo();
            List<CompiledMethodInfo> view = info.getMethods();

            assertThatThrownBy(() -> view.add(method("a")))
                .isInstanceOf(UnsupportedOperationException.class);
        }

        @Test
        void view_is_live_not_a_snapshot() {
            CompiledMethodsInfo info = new CompiledMethodsInfo();
            List<CompiledMethodInfo> view = info.getMethods();

            info.addMethod(method("a"));

            assertThat(view).hasSize(1);
        }
    }

    @Nested
    @DisplayName("addMethod")
    class AddMethod {

        @Test
        void ignores_null() {
            CompiledMethodsInfo info = new CompiledMethodsInfo();

            info.addMethod(null);

            assertThat(info.getMethods()).isEmpty();
        }

        @Test
        void appends_in_call_order() {
            CompiledMethodsInfo info = new CompiledMethodsInfo();
            CompiledMethodInfo first = method("a");
            CompiledMethodInfo second = method("b");

            info.addMethod(first);
            info.addMethod(second);

            assertThat(info.getMethods()).containsExactly(first, second);
        }
    }

    @Nested
    @DisplayName("sortMethods")
    class SortMethods {

        @Test
        void sorts_in_place_using_the_given_comparator() {
            CompiledMethodsInfo info = new CompiledMethodsInfo();
            CompiledMethodInfo zebra = method("zebra");
            CompiledMethodInfo apple = method("apple");
            info.addMethod(zebra);
            info.addMethod(apple);

            info.sortMethods(Comparator.comparing(CompiledMethodInfo::getMemberName));

            assertThat(info.getMethods()).containsExactly(apple, zebra);
        }
    }

    @Nested
    @DisplayName("getCompiledMemberCount")
    class GetCompiledMemberCount {

        @Test
        void empty_view_has_no_compiled_members() {
            CompiledMethodsInfo info = new CompiledMethodsInfo();

            assertThat(info.getCompiledMemberCount()).isZero();
        }

        @Test
        void counts_only_methods_with_at_least_one_emitted_compilation() {
            CompiledMethodInfo emitted = method("a");
            emitted.addCompilation(emittedEntry());

            CompiledMethodInfo notEmitted = method("b");
            notEmitted.addCompilation(queuedOnlyEntry());

            CompiledMethodsInfo info = CompiledMethodsInfo.of(List.of(emitted, notEmitted));

            assertThat(info.getCompiledMemberCount()).isEqualTo(1);
        }
    }

    @Nested
    @DisplayName("getCompilationCount")
    class GetCompilationCount {

        @Test
        void empty_view_has_no_compilations() {
            CompiledMethodsInfo info = new CompiledMethodsInfo();

            assertThat(info.getCompilationCount()).isZero();
        }

        @Test
        void aggregates_compilation_entries_across_all_methods() {
            CompiledMethodInfo first = method("a");
            first.addCompilation(emittedEntry());
            first.addCompilation(emittedEntry());

            CompiledMethodInfo second = method("b");
            second.addCompilation(emittedEntry());

            CompiledMethodsInfo info = CompiledMethodsInfo.of(List.of(first, second));

            assertThat(info.getCompilationCount()).isEqualTo(3);
        }
    }

    @Nested
    @DisplayName("getEmittedCount")
    class GetEmittedCount {

        @Test
        void counts_only_entries_with_an_nmethod_stage() {
            CompiledMethodInfo method = method("a");
            method.addCompilation(emittedEntry());
            method.addCompilation(queuedOnlyEntry());

            CompiledMethodsInfo info = CompiledMethodsInfo.of(List.of(method));

            assertThat(info.getEmittedCount()).isEqualTo(1);
        }
    }

    @Nested
    @DisplayName("getFailedCount")
    class GetFailedCount {

        @Test
        void counts_only_entries_with_a_failed_task_done() {
            CompiledMethodInfo method = method("a");
            method.addCompilation(failedEntry());
            method.addCompilation(emittedEntry());

            CompiledMethodsInfo info = CompiledMethodsInfo.of(List.of(method));

            assertThat(info.getFailedCount()).isEqualTo(1);
        }
    }

    @Nested
    @DisplayName("getStaleCount")
    class GetStaleCount {

        @Test
        void counts_only_stale_entries() {
            CompiledMethodInfo method = method("a");
            method.addCompilation(staleEntry());
            method.addCompilation(emittedEntry());

            CompiledMethodsInfo info = CompiledMethodsInfo.of(List.of(method));

            assertThat(info.getStaleCount()).isEqualTo(1);
        }
    }

    @Nested
    @DisplayName("getNativeBytesKnown")
    class GetNativeBytesKnown {

        @Test
        void zero_when_no_entries_have_a_native_size() {
            CompiledMethodInfo method = method("a");
            method.addCompilation(emittedEntry());

            CompiledMethodsInfo info = CompiledMethodsInfo.of(List.of(method));

            assertThat(info.getNativeBytesKnown()).isZero();
        }

        @Test
        void sums_native_size_across_all_entries_and_methods_ignoring_nulls() {
            CompiledMethodInfo first = method("a");
            first.addCompilation(nativeSizeEntry(100L));
            first.addCompilation(emittedEntry());

            CompiledMethodInfo second = method("b");
            second.addCompilation(nativeSizeEntry(50L));

            CompiledMethodsInfo info = CompiledMethodsInfo.of(List.of(first, second));

            assertThat(info.getNativeBytesKnown()).isEqualTo(150L);
        }
    }

    private static CompilationEntry compiledBy(com.observe.domain.compiled_methods.model.Compiler compiler) {
        return CompilationEntry.builder()
            .nmethod(CompilationEntry.NmethodInfo.builder().compiler(compiler).build())
            .build();
    }

    @Nested
    @DisplayName("getCompilationKinds")
    class GetCompilationKinds {

        @Test
        void groups_and_counts_by_kind() {
            CompiledMethodInfo method = method("a");
            method.addCompilation(withKind(CompilationKind.OSR));
            method.addCompilation(withKind(CompilationKind.OSR));
            method.addCompilation(withKind(CompilationKind.C2N));

            CompiledMethodsInfo info = CompiledMethodsInfo.of(List.of(method));

            assertThat(info.getCompilationKinds())
                .containsEntry(CompilationKind.OSR, 2L)
                .containsEntry(CompilationKind.C2N, 1L);
        }

        @Test
        void excludes_entries_with_no_kind() {
            CompiledMethodInfo method = method("a");
            method.addCompilation(queuedOnlyEntry());

            CompiledMethodsInfo info = CompiledMethodsInfo.of(List.of(method));

            assertThat(info.getCompilationKinds()).isEmpty();
        }
    }

    @Nested
    @DisplayName("getCompilers")
    class GetCompilers {

        @Test
        void empty_when_no_entries() {
            CompiledMethodsInfo info = new CompiledMethodsInfo();

            assertThat(info.getCompilers()).isEmpty();
        }

        @Test
        void groups_and_counts_by_compiler() {
            CompiledMethodInfo method = method("a");
            method.addCompilation(compiledBy(com.observe.domain.compiled_methods.model.Compiler.C1));
            method.addCompilation(compiledBy(com.observe.domain.compiled_methods.model.Compiler.C1));
            method.addCompilation(compiledBy(com.observe.domain.compiled_methods.model.Compiler.C2));

            CompiledMethodsInfo info = CompiledMethodsInfo.of(List.of(method));

            assertThat(info.getCompilers())
                .containsEntry(com.observe.domain.compiled_methods.model.Compiler.C1, 2L)
                .containsEntry(com.observe.domain.compiled_methods.model.Compiler.C2, 1L);
        }

        @Test
        void excludes_c2n_entries_even_though_they_have_a_compiler() {
            CompiledMethodInfo method = method("a");
            method.addCompilation(c2nC2Entry());

            CompiledMethodsInfo info = CompiledMethodsInfo.of(List.of(method));

            assertThat(info.getCompilers()).isEmpty();
        }

        @Test
        void excludes_entries_with_no_compiler() {
            CompiledMethodInfo method = method("a");
            method.addCompilation(queuedOnlyEntry());

            CompiledMethodsInfo info = CompiledMethodsInfo.of(List.of(method));

            assertThat(info.getCompilers()).isEmpty();
        }
    }

    // ---- fixtures ----

    private static CompiledMethodInfo method(String name) {
        return CompiledMethodInfo.builder().memberName(name).build();
    }

    private static CompilationEntry emittedEntry() {
        return CompilationEntry.builder()
            .nmethod(CompilationEntry.NmethodInfo.builder().build())
            .build();
    }

    private static CompilationEntry queuedOnlyEntry() {
        return CompilationEntry.builder()
            .queued(CompilationEntry.QueuedInfo.builder().stampSeconds(1.0).build())
            .build();
    }

    private static CompilationEntry failedEntry() {
        return CompilationEntry.builder()
            .taskDone(CompilationEntry.TaskDoneInfo.builder().success(false).build())
            .build();
    }

    private static CompilationEntry staleEntry() {
        return CompilationEntry.builder()
            .task(CompilationEntry.TaskInfo.builder().failureReason(S_REASON_STALE_TASK).build())
            .build();
    }

    private static CompilationEntry nativeSizeEntry(long size) {
        return CompilationEntry.builder()
            .taskDone(CompilationEntry.TaskDoneInfo.builder().nativeSize(size).build())
            .build();
    }

    @Nested
    @DisplayName("getLevelsCount")
    class GetLevelsCount {

        @Test
        void groups_and_counts_by_resolved_level() {
            CompiledMethodInfo method = method("a");
            method.addCompilation(withLevel(Level.LEVEL_1));
            method.addCompilation(withLevel(Level.LEVEL_1));
            method.addCompilation(withLevel(Level.LEVEL_4));

            CompiledMethodsInfo info = CompiledMethodsInfo.of(List.of(method));

            assertThat(info.getLevelsCount())
                .containsEntry(Level.LEVEL_1, 2L)
                .containsEntry(Level.LEVEL_4, 1L);
        }

        @Test
        void excludes_entries_that_resolve_to_no_level() {
            CompiledMethodInfo method = method("a");
            method.addCompilation(compiledBy(com.observe.domain.compiled_methods.model.Compiler.C1)); // no explicit level, not C2 -> null

            CompiledMethodsInfo info = CompiledMethodsInfo.of(List.of(method));

            assertThat(info.getLevelsCount()).isEmpty();
        }
    }

    private static CompilationEntry c2nC2Entry() {
        return CompilationEntry.builder()
            .nmethod(CompilationEntry.NmethodInfo.builder()
                .compiler(Compiler.C2)
                .compilationKind(CompilationKind.C2N)
                .build())
            .build();
    }

    private static CompilationEntry withKind(CompilationKind kind) {
        return CompilationEntry.builder()
            .nmethod(CompilationEntry.NmethodInfo.builder().compilationKind(kind).build())
            .build();
    }

    private static CompilationEntry withLevel(Level level) {
        return CompilationEntry.builder()
            .nmethod(CompilationEntry.NmethodInfo.builder().level(level).build())
            .build();
    }
}
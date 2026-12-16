package com.observe.session;

import com.observe.domain.analysis.model.methods.CompilationEntry;
import com.observe.domain.analysis.model.methods.CompiledMethodInfo;
import com.observe.domain.analysis.model.methods.Compiler;
import com.observe.domain.session.MethodFilter;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("MethodFilter")
class MethodFilterTest {

    @Nested
    @DisplayName("matchesSearchFilter")
    class MatchesSearchFilter {

        private CompiledMethodInfo methodWith(Compiler compiler) {
            CompiledMethodInfo method = CompiledMethodInfo.builder()
                .memberName("compute")
                .classSignature("com.demo.service.Alpha")
                .build();
            method.addCompilation(CompilationEntry.builder()
                .nmethod(CompilationEntry.NmethodInfo.builder().compiler(compiler).build())
                .build());
            return method;
        }

        @Test
        void matches_the_member_name_class_and_last_compilation_parts() {
            CompiledMethodInfo method = methodWith(Compiler.C2);

            assertThat(MethodFilter.matchesSearchFilter(method, "comp")).isTrue();
            assertThat(MethodFilter.matchesSearchFilter(method, "demo.service")).isTrue();
            assertThat(MethodFilter.matchesSearchFilter(method, "c2")).isTrue();
            assertThat(MethodFilter.matchesSearchFilter(method, "zzz")).isFalse();
        }

        @Test
        void matches_case_insensitively_across_a_multi_word_needle() {
            CompiledMethodInfo method = methodWith(Compiler.C1);

            // The fields are joined in order, so the needle must follow it.
            assertThat(MethodFilter.matchesSearchFilter(method, "COMPUTE com.demo")).isTrue();
            assertThat(MethodFilter.matchesSearchFilter(method, "com.demo compute")).isFalse();
        }

        @Test
        void skips_missing_parts_and_matches_blank_words() {
            CompiledMethodInfo bare = CompiledMethodInfo.builder().memberName("run").build();

            assertThat(MethodFilter.matchesSearchFilter(bare, "RUN")).isTrue();
            assertThat(MethodFilter.matchesSearchFilter(bare, "com")).isFalse();
            assertThat(MethodFilter.matchesSearchFilter(bare, "  ")).isTrue();
            assertThat(MethodFilter.matchesSearchFilter(bare, null)).isTrue();
        }
    }

    @Nested
    @DisplayName("matchesAnyPackageFilter")
    class MatchesAnyPackageFilter {
        @Test
        void matches_the_token_package_and_its_sub_packages() {
            assertThat(MethodFilter.matchesAnyPackageFilter(
                "com.observe.Alpha", List.of("com.observe"))).isTrue();
            assertThat(MethodFilter.matchesAnyPackageFilter(
                "com.observe.demo.Beta", List.of("com.observe"))).isTrue();
            assertThat(MethodFilter.matchesAnyPackageFilter(
                "com.observe.demo.service.Deep", List.of("com.observe"))).isTrue();
        }

        @Test
        void rejects_partial_name_collisions_and_foreign_packages() {
            assertThat(MethodFilter.matchesAnyPackageFilter(
                "com.observer.Watch", List.of("com.observe"))).isFalse();
            assertThat(MethodFilter.matchesAnyPackageFilter(
                "org.observe.Alpha", List.of("com.observe"))).isFalse();
            assertThat(MethodFilter.matchesAnyPackageFilter(
                "com.observed.deep.Thing", List.of("com.observe"))).isFalse();
        }

        @Test
        void applies_or_semantics_across_tokens() {
            List<String> tokens = List.of("com.observe", "java.util.concurrent");

            assertThat(MethodFilter.matchesAnyPackageFilter(
                "java.util.concurrent.Tool", tokens)).isTrue();
            assertThat(MethodFilter.matchesAnyPackageFilter(
                "com.observe.demo.Beta", tokens)).isTrue();
            assertThat(MethodFilter.matchesAnyPackageFilter(
                "com.observer.Watch", tokens)).isFalse();
        }

        @Test
        void ignores_blank_tokens_and_methods_without_a_class() {
            assertThat(MethodFilter.matchesAnyPackageFilter(
                "com.observe.Alpha", List.of("  ", ""))).isFalse();
            assertThat(MethodFilter.matchesAnyPackageFilter(
                null, List.of("com.observe"))).isFalse();
            assertThat(MethodFilter.matchesAnyPackageFilter(
                null, List.of())).isFalse();
        }
    }
}

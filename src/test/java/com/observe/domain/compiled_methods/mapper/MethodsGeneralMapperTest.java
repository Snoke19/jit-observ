package com.observe.domain.compiled_methods.mapper;

import com.observe.domain.compiled_methods.model.*;
import com.observe.domain.compiled_methods.model.CompilationEntry.NmethodInfo;
import com.observe.domain.compiled_methods.model.CompilationEntry.QueuedInfo;
import com.observe.domain.compiled_methods.model.CompilationEntry.TaskDoneInfo;
import com.observe.domain.compiled_methods.model.CompilationEntry.TaskInfo;
import com.observe.domain.compiled_methods.model.Compiler;
import com.observe.domain.session.dto.methods.CompiledMethodDto;
import com.observe.domain.session.dto.methods.CompiledMethodsDto;
import com.observe.domain.session.dto.methods.CompiledMethodsStatisticsDto;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.*;

import static com.chrisnewland.jitwatch.core.JITWatchConstants.S_REASON_STALE_TASK;
import static org.assertj.core.api.Assertions.assertThat;

class MethodsGeneralMapperTest {

    private final MethodsGeneralMapper mapper = MethodsGeneralMapper.INSTANCE;

    @Nested
    @DisplayName("toMethod")
    class ToMethod {

        @Test
        void null_method_maps_to_null() {
            assertThat(mapper.toMethod(null)).isNull();
        }

        @Test
        void method_id_is_stringified() {
            CompiledMethodInfo method = CompiledMethodInfo.builder()
                .memberName("bar")
                .build();

            CompiledMethodDto dto = mapper.toMethod(method);

            assertThat(dto.getMethodId()).isEqualTo(method.getMethodId().toString());
            assertThat(UUID.fromString(dto.getMethodId())).isEqualTo(method.getMethodId());
        }

        @Test
        void member_name_and_class_signature_are_renamed() {
            CompiledMethodInfo method = CompiledMethodInfo.builder()
                .memberName("bar")
                .classSignature("Lcom/example/Foo;")
                .build();

            CompiledMethodDto dto = mapper.toMethod(method);

            assertThat(dto.getMethodName()).isEqualTo("bar");
            assertThat(dto.getSignature()).isEqualTo("Lcom/example/Foo;");
        }

        @Test
        void return_type_name_is_delegated_to_the_simplifier() {
            CompiledMethodInfo method = CompiledMethodInfo.builder()
                .returnTypeName("java/lang/String")
                .build();

            CompiledMethodDto dto = mapper.toMethod(method);

            assertThat(dto.getReturnTypeName()).isEqualTo(SimpleTypeNames.simple("java/lang/String"));
        }

        @Test
        void param_type_names_are_delegated_to_the_simplifier() {
            String[] paramTypeNames = {"int", "java/lang/String", "java/util/List"};
            CompiledMethodInfo method = CompiledMethodInfo.builder()
                .paramTypeNames(paramTypeNames)
                .build();

            CompiledMethodDto dto = mapper.toMethod(method);

            assertThat(dto.getParamTypeNames()).containsExactly(SimpleTypeNames.simpleAll(paramTypeNames));
        }

        @Test
        void empty_param_type_names_stay_empty() {
            CompiledMethodInfo method = CompiledMethodInfo.builder()
                .paramTypeNames(new String[0])
                .build();

            CompiledMethodDto dto = mapper.toMethod(method);

            assertThat(dto.getParamTypeNames()).isNotNull();
            assertThat(dto.getParamTypeNames()).isEmpty();
        }

        @Test
        void absent_type_names_are_delegated_to_the_simplifier() {
            CompiledMethodInfo method = CompiledMethodInfo.builder()
                .memberName("bar")
                .build();

            CompiledMethodDto dto = mapper.toMethod(method);

            assertThat(dto.getReturnTypeName()).isEqualTo(SimpleTypeNames.simple(null));
            assertThat(dto.getParamTypeNames()).isEqualTo(SimpleTypeNames.simpleAll(null));
        }

        @Test
        void method_without_compilations_maps_last_fields_to_null() {
            CompiledMethodInfo method = CompiledMethodInfo.builder()
                .memberName("bar")
                .build();

            CompiledMethodDto dto = mapper.toMethod(method);

            assertThat(dto.getCompileId()).isNull();
            assertThat(dto.getLastCompiler()).isNull();
            assertThat(dto.getLastCompilationKind()).isNull();
            assertThat(dto.getLastLevel()).isNull();
            assertThat(dto.getIicount()).isNull();
            assertThat(dto.getNativeSize()).isNull();
            assertThat(dto.getQueuedMillis()).isNull();
            assertThat(dto.getCompileStartMillis()).isNull();
            assertThat(dto.getMethodEmitMillis()).isNull();
            assertThat(dto.getStale()).isFalse();
            assertThat(dto.getTotalCompiles()).isZero();
            assertThat(dto.getCompilerCounts()).isNotNull();
            assertThat(dto.getCompilerCounts()).isEmpty();
        }

        @Test
        void queued_only_compilation_still_produces_a_row() {
            CompiledMethodInfo method = CompiledMethodInfo.builder().build();
            method.addCompilation(CompilationEntry.builder()
                .compileId("1")
                .queued(QueuedInfo.builder().stampMillis(1.2).build())
                .build());

            CompiledMethodDto dto = mapper.toMethod(method);

            assertThat(dto.getCompileId()).isEqualTo("1");
            assertThat(dto.getQueuedMillis()).isEqualTo(1.2);
            assertThat(dto.getCompileStartMillis()).isNull();
            assertThat(dto.getMethodEmitMillis()).isNull();
            assertThat(dto.getIicount()).isNull();
            assertThat(dto.getNativeSize()).isNull();
            assertThat(dto.getTotalCompiles()).isEqualTo(1);
        }

        @ParameterizedTest
        @EnumSource(Compiler.class)
        void every_compiler_round_trips(Compiler compiler) {
            CompiledMethodInfo method = CompiledMethodInfo.builder().build();
            method.addCompilation(CompilationEntry.builder()
                .nmethod(NmethodInfo.builder().compiler(compiler).build())
                .build());

            CompiledMethodDto dto = mapper.toMethod(method);

            assertThat(dto.getLastCompiler()).isEqualTo(compiler);
        }

        @ParameterizedTest
        @EnumSource(Level.class)
        void every_level_round_trips(Level level) {
            CompiledMethodInfo method = CompiledMethodInfo.builder().build();
            method.addCompilation(CompilationEntry.builder()
                .nmethod(NmethodInfo.builder().level(level).build())
                .build());

            CompiledMethodDto dto = mapper.toMethod(method);

            assertThat(dto.getLastLevel()).isEqualTo(level);
        }

        @ParameterizedTest
        @EnumSource(CompilationKind.class)
        void every_compilation_kind_round_trips(CompilationKind kind) {
            CompiledMethodInfo method = CompiledMethodInfo.builder().build();
            method.addCompilation(CompilationEntry.builder()
                .nmethod(NmethodInfo.builder().compilationKind(kind).build())
                .build());

            CompiledMethodDto dto = mapper.toMethod(method);

            assertThat(dto.getLastCompilationKind()).isEqualTo(kind);
        }

        @Nested
        @DisplayName("last compilation summary")
        class LastCompilationSummary {

            @Test
            void maps_every_last_compilation_field() {
                CompiledMethodInfo method = CompiledMethodInfo.builder().build();
                method.addCompilation(CompilationEntry.builder()
                    .compileId("42")
                    .queued(QueuedInfo.builder().stampMillis(1.2).iicount(10L).level(Level.LEVEL_1).build())
                    .task(TaskInfo.builder()
                        .stampMillis(1.3)
                        .iicount(20_000L)
                        .compiler(Compiler.C2)
                        .level(Level.LEVEL_3)
                        .compilationKind(CompilationKind.OSR)
                        .build())
                    .taskDone(TaskDoneInfo.builder().success(true).nativeSize(4096L).build())
                    .nmethod(NmethodInfo.builder()
                        .stampMillis(1.4)
                        .compiler(Compiler.C2)
                        .level(Level.LEVEL_4)
                        .compilationKind(CompilationKind.OSR)
                        .build())
                    .build());

                CompiledMethodDto dto = mapper.toMethod(method);

                assertThat(dto.getCompileId()).isEqualTo("42");
                assertThat(dto.getLastCompiler()).isEqualTo(Compiler.C2);
                assertThat(dto.getLastCompilationKind()).isEqualTo(CompilationKind.OSR);
                assertThat(dto.getLastLevel()).isEqualTo(Level.LEVEL_4);
                assertThat(dto.getIicount()).isEqualTo(10L);
                assertThat(dto.getNativeSize()).isEqualTo(4096L);
                assertThat(dto.getQueuedMillis()).isEqualTo(1.2);
                assertThat(dto.getCompileStartMillis()).isEqualTo(1.3);
                assertThat(dto.getMethodEmitMillis()).isEqualTo(1.4);
                assertThat(dto.getStale()).isFalse();
                assertThat(dto.getTotalCompiles()).isEqualTo(1);
            }

            @Test
            void nmethod_level_wins_over_task_and_queued_level() {
                CompiledMethodInfo method = CompiledMethodInfo.builder().build();
                method.addCompilation(CompilationEntry.builder()
                    .queued(QueuedInfo.builder().level(Level.LEVEL_1).build())
                    .task(TaskInfo.builder().level(Level.LEVEL_2).build())
                    .nmethod(NmethodInfo.builder().level(Level.LEVEL_3).build())
                    .build());

                CompiledMethodDto dto = mapper.toMethod(method);

                assertThat(dto.getLastLevel()).isEqualTo(Level.LEVEL_3);
            }

            @Test
            void uses_the_last_compilation_not_the_first() {
                CompiledMethodInfo method = CompiledMethodInfo.builder().build();
                method.addCompilation(CompilationEntry.builder()
                    .compileId("1")
                    .queued(QueuedInfo.builder().iicount(5L).build())
                    .task(TaskInfo.builder().iicount(10L).build())
                    .taskDone(TaskDoneInfo.builder().nativeSize(100L).build())
                    .nmethod(NmethodInfo.builder().stampMillis(1.0).level(Level.LEVEL_1).build())
                    .build());
                method.addCompilation(CompilationEntry.builder()
                    .compileId("2")
                    .queued(QueuedInfo.builder().iicount(10L).build())
                    .task(TaskInfo.builder().iicount(90L).build())
                    .taskDone(TaskDoneInfo.builder().nativeSize(900L).build())
                    .nmethod(NmethodInfo.builder().stampMillis(5.0).level(Level.LEVEL_4).build())
                    .build());

                CompiledMethodDto dto = mapper.toMethod(method);

                assertThat(dto.getCompileId()).isEqualTo("2");
                assertThat(dto.getLastLevel()).isEqualTo(Level.LEVEL_4);
                assertThat(dto.getIicount()).isEqualTo(10L);
                assertThat(dto.getNativeSize()).isEqualTo(900L);
                assertThat(dto.getMethodEmitMillis()).isEqualTo(5.0);
                assertThat(dto.getTotalCompiles()).isEqualTo(2);
            }

            @Test
            void timestamps_are_copied_without_rounding() {
                CompiledMethodInfo method = CompiledMethodInfo.builder().build();
                method.addCompilation(CompilationEntry.builder()
                    .queued(QueuedInfo.builder().stampMillis(0.123456789).build())
                    .task(TaskInfo.builder().stampMillis(1.000000001).build())
                    .nmethod(NmethodInfo.builder().stampMillis(12345.678901234).build())
                    .build());

                CompiledMethodDto dto = mapper.toMethod(method);

                assertThat(dto.getQueuedMillis()).isEqualTo(0.123456789);
                assertThat(dto.getCompileStartMillis()).isEqualTo(1.000000001);
                assertThat(dto.getMethodEmitMillis()).isEqualTo(12345.678901234);
            }
        }

        @Nested
        @DisplayName("stale")
        class StaleFlag {

            @Test
            void true_when_the_last_compilation_is_stale() {
                CompiledMethodInfo method = CompiledMethodInfo.builder().build();
                method.addCompilation(CompilationEntry.builder()
                    .compileId("1")
                    .task(TaskInfo.builder().failureReason(S_REASON_STALE_TASK).build())
                    .build());

                CompiledMethodDto dto = mapper.toMethod(method);

                assertThat(dto.getStale()).isTrue();
            }

            @Test
            void false_when_an_earlier_compilation_was_stale_but_the_last_is_not() {
                CompiledMethodInfo method = CompiledMethodInfo.builder().build();
                method.addCompilation(CompilationEntry.builder()
                    .compileId("1")
                    .task(TaskInfo.builder().failureReason(S_REASON_STALE_TASK).build())
                    .build());
                method.addCompilation(CompilationEntry.builder()
                    .compileId("2")
                    .nmethod(NmethodInfo.builder().build())
                    .build());

                CompiledMethodDto dto = mapper.toMethod(method);

                assertThat(dto.getStale()).isFalse();
                assertThat(dto.getCompileId()).isEqualTo("2");
            }

            @ParameterizedTest
            @ValueSource(strings = {"", " ", "compilation failed", "STALE TASK", "stale task "})
            void false_for_any_other_failure_reason(String reason) {
                CompiledMethodInfo method = CompiledMethodInfo.builder().build();
                method.addCompilation(CompilationEntry.builder()
                    .task(TaskInfo.builder().failureReason(reason).build())
                    .build());

                CompiledMethodDto dto = mapper.toMethod(method);

                assertThat(dto.getStale()).isFalse();
            }
        }

        @Nested
        @DisplayName("counts")
        class Counts {

            @Test
            void total_compiles_counts_attempts_not_emissions() {
                CompiledMethodInfo method = CompiledMethodInfo.builder().build();
                method.addCompilation(CompilationEntry.builder()
                    .queued(QueuedInfo.builder().build())
                    .build());
                method.addCompilation(CompilationEntry.builder()
                    .task(TaskInfo.builder().failureReason(S_REASON_STALE_TASK).build())
                    .build());
                method.addCompilation(CompilationEntry.builder()
                    .nmethod(NmethodInfo.builder().build())
                    .build());

                CompiledMethodDto dto = mapper.toMethod(method);

                assertThat(dto.getTotalCompiles()).isEqualTo(3);
                assertThat(method.getEmittedCount()).isEqualTo(1);
                assertThat(method.isEmitted()).isTrue();
            }

            @Test
            void compiler_counts_has_one_entry_per_compilation_in_order() {
                CompiledMethodInfo method = CompiledMethodInfo.builder().build();
                method.addCompilation(CompilationEntry.builder()
                    .nmethod(NmethodInfo.builder()
                        .compiler(Compiler.C2)
                        .compilationKind(CompilationKind.OSR)
                        .build())
                    .build());
                method.addCompilation(CompilationEntry.builder()
                    .nmethod(NmethodInfo.builder()
                        .compiler(Compiler.C2)
                        .compilationKind(CompilationKind.C2N)
                        .build())
                    .build());

                CompiledMethodDto dto = mapper.toMethod(method);

                assertThat(dto.getCompilerCounts()).containsExactly(
                    new CompiledMethodDto.CompilerCompilationCount(Compiler.C2, CompilationKind.OSR),
                    new CompiledMethodDto.CompilerCompilationCount(Compiler.C2, CompilationKind.C2N));
            }

            @Test
            void compiler_counts_size_matches_total_compiles() {
                CompiledMethodInfo method = CompiledMethodInfo.builder().build();
                method.addCompilation(CompilationEntry.builder()
                    .queued(QueuedInfo.builder().build())
                    .build());
                method.addCompilation(CompilationEntry.builder()
                    .nmethod(NmethodInfo.builder().compiler(Compiler.C2).build())
                    .build());

                CompiledMethodDto dto = mapper.toMethod(method);

                assertThat(dto.getCompilerCounts()).hasSize(2);
                assertThat(dto.getTotalCompiles()).isEqualTo(2);
            }

            @Test
            void null_compilations_are_ignored_by_add_compilation() {
                CompiledMethodInfo method = CompiledMethodInfo.builder().build();
                method.addCompilation(null);
                method.addCompilation(CompilationEntry.builder().compileId("1").build());

                CompiledMethodDto dto = mapper.toMethod(method);

                assertThat(dto.getTotalCompiles()).isEqualTo(1);
                assertThat(dto.getCompilerCounts()).hasSize(1);
                assertThat(dto.getCompileId()).isEqualTo("1");
            }
        }
    }

    @Nested
    @DisplayName("toMethods")
    class ToMethods {

        @Test
        void null_list_maps_to_null() {
            assertThat(mapper.toMethods(null)).isNull();
        }

        @Test
        void empty_list_maps_to_empty_list() {
            List<CompiledMethodDto> dtos = mapper.toMethods(List.of());

            assertThat(dtos).isNotNull();
            assertThat(dtos).isEmpty();
        }

        @Test
        void elements_are_mapped_with_to_method() {
            CompiledMethodInfo first = CompiledMethodInfo.builder()
                .memberName("foo")
                .build();
            CompiledMethodInfo second = CompiledMethodInfo.builder()
                .memberName("bar")
                .build();

            List<CompiledMethodDto> dtos = mapper.toMethods(List.of(first, second));

            assertThat(dtos).hasSize(2);
            assertThat(dtos.get(0).getMethodId()).isEqualTo(first.getMethodId().toString());
            assertThat(dtos.get(0).getMethodName()).isEqualTo("foo");
            assertThat(dtos.get(1).getMethodId()).isEqualTo(second.getMethodId().toString());
            assertThat(dtos.get(1).getMethodName()).isEqualTo("bar");
        }

        @Test
        void order_is_preserved() {
            CompiledMethodInfo first = CompiledMethodInfo.builder().memberName("a").build();
            CompiledMethodInfo second = CompiledMethodInfo.builder().memberName("b").build();
            CompiledMethodInfo third = CompiledMethodInfo.builder().memberName("c").build();

            List<CompiledMethodDto> dtos = mapper.toMethods(List.of(first, second, third));

            assertThat(dtos).extracting(CompiledMethodDto::getMethodName).containsExactly("a", "b", "c");
        }

        @Test
        void null_elements_map_to_null_elements() {
            List<CompiledMethodInfo> methods = new ArrayList<>(
                Arrays.asList(null, CompiledMethodInfo.builder().memberName("bar").build()));

            List<CompiledMethodDto> dtos = mapper.toMethods(methods);

            assertThat(dtos).hasSize(2);
            assertThat(dtos.get(0)).isNull();
            assertThat(dtos.get(1)).isNotNull();
            assertThat(dtos.get(1).getMethodName()).isEqualTo("bar");
        }

        @Test
        void result_list_is_independent_of_the_source_list() {
            List<CompiledMethodInfo> methods = new ArrayList<>(
                List.of(CompiledMethodInfo.builder().build()));

            List<CompiledMethodDto> dtos = mapper.toMethods(methods);
            dtos.clear();

            assertThat(dtos).isEmpty();
            assertThat(methods).hasSize(1);
        }
    }

    @Nested
    @DisplayName("toDto")
    class ToDto {

        @Test
        void null_source_maps_to_null() {
            assertThat(mapper.toDto(null)).isNull();
            assertThat(mapper.toStatisticsDto(null)).isNull();
        }

        @Test
        void empty_source_maps_to_zero_counters_and_empty_collections() {
            CompiledMethodsInfo source = CompiledMethodsInfo.of(List.of());

            CompiledMethodsDto dto = mapper.toDto(source);
            CompiledMethodsStatisticsDto statistics = mapper.toStatisticsDto(source);

            assertThat(statistics.getCompiledMemberCount()).isZero();
            assertThat(statistics.getCompilationCount()).isZero();
            assertThat(statistics.getEmittedCount()).isZero();
            assertThat(statistics.getFailedCount()).isZero();
            assertThat(statistics.getStaleCount()).isZero();
            assertThat(statistics.getNativeBytesKnown()).isZero();
            assertThat(statistics.getCompilersCount()).isNotNull();
            assertThat(statistics.getCompilersCount()).isEmpty();
            assertThat(statistics.getCompilationKindsCount()).isNotNull();
            assertThat(statistics.getCompilationKindsCount()).isEmpty();
            assertThat(statistics.getLevelsCount()).isNotNull();
            assertThat(statistics.getLevelsCount()).isEmpty();
            assertThat(dto.getMethods()).isNotNull();
            assertThat(dto.getMethods()).isEmpty();
        }

        @Test
        void maps_all_aggregates_across_every_method() {
            CompiledMethodInfo first = CompiledMethodInfo.builder().memberName("foo").build();
            first.addCompilation(CompilationEntry.builder()
                .compileId("1")
                .task(TaskInfo.builder().iicount(10L).build())
                .taskDone(TaskDoneInfo.builder().success(true).nativeSize(1000L).build())
                .nmethod(NmethodInfo.builder()
                    .compiler(Compiler.C2)
                    .level(Level.LEVEL_4)
                    .compilationKind(CompilationKind.OSR)
                    .build())
                .build());
            first.addCompilation(CompilationEntry.builder()
                .compileId("2")
                .task(TaskInfo.builder().failureReason(S_REASON_STALE_TASK).build())
                .taskDone(TaskDoneInfo.builder().success(false).build())
                .build());

            CompiledMethodInfo second = CompiledMethodInfo.builder().memberName("bar").build();
            second.addCompilation(CompilationEntry.builder()
                .compileId("3")
                .taskDone(TaskDoneInfo.builder().success(true).nativeSize(2000L).build())
                .nmethod(NmethodInfo.builder()
                    .compiler(Compiler.C1)
                    .level(Level.LEVEL_1)
                    .compilationKind(CompilationKind.C2N)
                    .build())
                .build());
            second.addCompilation(CompilationEntry.builder()
                .compileId("4")
                .queued(QueuedInfo.builder().stampMillis(1.0).build())
                .build());

            CompiledMethodsInfo source = CompiledMethodsInfo.of(List.of(first, second));

            CompiledMethodsDto methods = mapper.toDto(source);
            CompiledMethodsStatisticsDto dto = mapper.toStatisticsDto(source);

            assertThat(dto.getCompiledMemberCount()).isEqualTo(2);
            assertThat(dto.getCompilationCount()).isEqualTo(4);
            assertThat(dto.getEmittedCount()).isEqualTo(2);
            assertThat(dto.getFailedCount()).isEqualTo(1);
            assertThat(dto.getStaleCount()).isEqualTo(1);
            assertThat(dto.getNativeBytesKnown()).isEqualTo(3000L);
            assertThat(dto.getCompilersCount()).isEqualTo(Map.of(Compiler.C2, 1L));
            assertThat(dto.getCompilationKindsCount())
                .isEqualTo(Map.of(CompilationKind.OSR, 1L, CompilationKind.C2N, 1L));
            assertThat(dto.getLevelsCount()).isEqualTo(Map.of(Level.LEVEL_4, 1L, Level.LEVEL_1, 1L));
            assertThat(methods.getMethods()).hasSize(2);
        }

        @Test
        void emitted_count_counts_compilations_not_methods() {
            CompiledMethodInfo method = CompiledMethodInfo.builder().build();
            method.addCompilation(CompilationEntry.builder()
                .nmethod(NmethodInfo.builder().compiler(Compiler.C2).build())
                .build());
            method.addCompilation(CompilationEntry.builder()
                .nmethod(NmethodInfo.builder().compiler(Compiler.C2).build())
                .build());
            method.addCompilation(CompilationEntry.builder()
                .nmethod(NmethodInfo.builder().compiler(Compiler.C2).build())
                .build());

            CompiledMethodsStatisticsDto dto = mapper.toStatisticsDto(CompiledMethodsInfo.of(List.of(method)));

            assertThat(dto.getCompiledMemberCount()).isEqualTo(1);
            assertThat(dto.getEmittedCount()).isEqualTo(3);
            assertThat(dto.getCompilationCount()).isEqualTo(3);
        }

        @Test
        void methods_without_compilations_appear_as_rows_but_not_as_compiled_members() {
            CompiledMethodInfo idle = CompiledMethodInfo.builder().memberName("idle").build();
            CompiledMethodInfo active = CompiledMethodInfo.builder().memberName("active").build();
            active.addCompilation(CompilationEntry.builder()
                .nmethod(NmethodInfo.builder().compiler(Compiler.C2).build())
                .build());
            CompiledMethodsInfo source = CompiledMethodsInfo.of(List.of(idle, active));

            CompiledMethodsDto dto = mapper.toDto(source);
            CompiledMethodsStatisticsDto statistics = mapper.toStatisticsDto(source);

            assertThat(dto.getMethods()).hasSize(2);
            assertThat(statistics.getCompiledMemberCount()).isEqualTo(1);
            assertThat(statistics.getCompilationCount()).isEqualTo(1);
            assertThat(dto.getMethods().get(0).getTotalCompiles()).isZero();
            assertThat(dto.getMethods().get(1).getTotalCompiles()).isEqualTo(1);
        }

        @Test
        void native_bytes_known_sums_only_present_native_sizes() {
            CompiledMethodInfo method = CompiledMethodInfo.builder().build();
            method.addCompilation(CompilationEntry.builder()
                .taskDone(TaskDoneInfo.builder().nativeSize(100L).build())
                .build());
            method.addCompilation(CompilationEntry.builder()
                .taskDone(TaskDoneInfo.builder().nativeSize(250L).build())
                .build());
            method.addCompilation(CompilationEntry.builder()
                .taskDone(TaskDoneInfo.builder().build())
                .build());
            method.addCompilation(CompilationEntry.builder()
                .queued(QueuedInfo.builder().build())
                .build());

            CompiledMethodsStatisticsDto dto = mapper.toStatisticsDto(CompiledMethodsInfo.of(List.of(method)));

            assertThat(dto.getNativeBytesKnown()).isEqualTo(350L);
            assertThat(dto.getCompilationCount()).isEqualTo(4);
        }

        @Test
        void failed_count_ignores_stale_tasks_that_never_reported_failure() {
            CompiledMethodInfo method = CompiledMethodInfo.builder().build();
            method.addCompilation(CompilationEntry.builder()
                .task(TaskInfo.builder().failureReason(S_REASON_STALE_TASK).build())
                .build());

            CompiledMethodsStatisticsDto dto = mapper.toStatisticsDto(CompiledMethodsInfo.of(List.of(method)));

            assertThat(dto.getStaleCount()).isEqualTo(1);
            assertThat(dto.getFailedCount()).isZero();
        }

        @Test
        void stale_count_ignores_failures_with_another_reason() {
            CompiledMethodInfo method = CompiledMethodInfo.builder().build();
            method.addCompilation(CompilationEntry.builder()
                .task(TaskInfo.builder().failureReason("compilation failed").build())
                .taskDone(TaskDoneInfo.builder().success(false).build())
                .build());

            CompiledMethodsStatisticsDto dto = mapper.toStatisticsDto(CompiledMethodsInfo.of(List.of(method)));

            assertThat(dto.getFailedCount()).isEqualTo(1);
            assertThat(dto.getStaleCount()).isZero();
        }

        @Test
        void successful_compilations_are_not_counted_as_failed() {
            CompiledMethodInfo method = CompiledMethodInfo.builder().build();
            method.addCompilation(CompilationEntry.builder()
                .taskDone(TaskDoneInfo.builder().success(true).build())
                .nmethod(NmethodInfo.builder().compiler(Compiler.C2).build())
                .build());

            CompiledMethodsStatisticsDto dto = mapper.toStatisticsDto(CompiledMethodsInfo.of(List.of(method)));

            assertThat(dto.getFailedCount()).isZero();
            assertThat(dto.getEmittedCount()).isEqualTo(1);
        }

        @Test
        void methods_are_mapped_in_source_order() {
            CompiledMethodInfo first = CompiledMethodInfo.builder().memberName("a").build();
            CompiledMethodInfo second = CompiledMethodInfo.builder().memberName("b").build();
            CompiledMethodInfo third = CompiledMethodInfo.builder().memberName("c").build();

            CompiledMethodsDto dto = mapper.toDto(CompiledMethodsInfo.of(List.of(first, second, third)));

            assertThat(dto.getMethods()).extracting(CompiledMethodDto::getMethodName).containsExactly("a", "b", "c");
        }

        @Test
        void source_sorting_is_reflected_in_the_dto() {
            CompiledMethodInfo first = CompiledMethodInfo.builder().memberName("c").build();
            CompiledMethodInfo second = CompiledMethodInfo.builder().memberName("a").build();
            CompiledMethodInfo third = CompiledMethodInfo.builder().memberName("b").build();
            CompiledMethodsInfo source = CompiledMethodsInfo.of(List.of(first, second, third));

            source.sortMethods(Comparator.comparing(CompiledMethodInfo::getMemberName));
            CompiledMethodsDto dto = mapper.toDto(source);

            assertThat(dto.getMethods()).extracting(CompiledMethodDto::getMethodName).containsExactly("a", "b", "c");
        }

        @Test
        void null_methods_are_dropped_by_the_factory() {
            CompiledMethodInfo method = CompiledMethodInfo.builder().memberName("bar").build();

            CompiledMethodsDto dto = mapper.toDto(CompiledMethodsInfo.of(Arrays.asList(null, method)));

            assertThat(dto.getMethods()).hasSize(1);
            assertThat(dto.getMethods().get(0).getMethodName()).isEqualTo("bar");
        }

        @Test
        void dto_methods_list_is_independent_of_the_unmodifiable_source_view() {
            CompiledMethodsInfo source = CompiledMethodsInfo.of(
                List.of(CompiledMethodInfo.builder().build()));

            CompiledMethodsDto dto = mapper.toDto(source);
            dto.getMethods().clear();

            assertThat(dto.getMethods()).isEmpty();
            assertThat(source.getMethods()).hasSize(1);
        }

        @ParameterizedTest
        @EnumSource(Compiler.class)
        void every_compiler_is_counted(Compiler compiler) {
            CompiledMethodInfo method = CompiledMethodInfo.builder().build();
            method.addCompilation(CompilationEntry.builder()
                .nmethod(NmethodInfo.builder()
                    .compiler(compiler)
                    .compilationKind(CompilationKind.OSR)
                    .build())
                .build());

            CompiledMethodsStatisticsDto dto = mapper.toStatisticsDto(CompiledMethodsInfo.of(List.of(method)));

            assertThat(dto.getCompilersCount()).isEqualTo(Map.of(compiler, 1L));
        }

        @ParameterizedTest
        @EnumSource(Level.class)
        void every_level_is_counted(Level level) {
            CompiledMethodInfo method = CompiledMethodInfo.builder().build();
            method.addCompilation(CompilationEntry.builder()
                .nmethod(NmethodInfo.builder().level(level).build())
                .build());

            CompiledMethodsStatisticsDto dto = mapper.toStatisticsDto(CompiledMethodsInfo.of(List.of(method)));

            assertThat(dto.getLevelsCount()).isEqualTo(Map.of(level, 1L));
        }

        @ParameterizedTest
        @EnumSource(CompilationKind.class)
        void every_compilation_kind_is_counted(CompilationKind kind) {
            CompiledMethodInfo method = CompiledMethodInfo.builder().build();
            method.addCompilation(CompilationEntry.builder()
                .nmethod(NmethodInfo.builder().compilationKind(kind).build())
                .build());

            CompiledMethodsStatisticsDto dto = mapper.toStatisticsDto(CompiledMethodsInfo.of(List.of(method)));

            assertThat(dto.getCompilationKindsCount()).isEqualTo(Map.of(kind, 1L));
        }

        @Nested
        @DisplayName("compilersCount exclusions")
        class CompilersCountExclusions {

            @Test
            void c2n_compilations_are_excluded_from_compilers_but_not_from_kinds() {
                CompiledMethodInfo method = CompiledMethodInfo.builder().build();
                method.addCompilation(CompilationEntry.builder()
                    .nmethod(NmethodInfo.builder()
                        .compiler(Compiler.C2)
                        .compilationKind(CompilationKind.C2N)
                        .build())
                    .build());

                CompiledMethodsStatisticsDto dto = mapper.toStatisticsDto(CompiledMethodsInfo.of(List.of(method)));

                assertThat(dto.getCompilersCount()).isEmpty();
                assertThat(dto.getCompilationKindsCount()).isEqualTo(Map.of(CompilationKind.C2N, 1L));
                assertThat(dto.getCompilationCount()).isEqualTo(1);
                assertThat(dto.getEmittedCount()).isEqualTo(1);
            }

            @Test
            void compilations_without_a_compiler_are_omitted() {
                CompiledMethodInfo method = CompiledMethodInfo.builder().build();
                method.addCompilation(CompilationEntry.builder()
                    .nmethod(NmethodInfo.builder().compilationKind(CompilationKind.OSR).build())
                    .build());

                CompiledMethodsStatisticsDto dto = mapper.toStatisticsDto(CompiledMethodsInfo.of(List.of(method)));

                assertThat(dto.getCompilersCount()).isEmpty();
                assertThat(dto.getCompilationKindsCount()).isEqualTo(Map.of(CompilationKind.OSR, 1L));
            }

            @Test
            void queued_only_compilations_are_omitted() {
                CompiledMethodInfo method = CompiledMethodInfo.builder().build();
                method.addCompilation(CompilationEntry.builder()
                    .queued(QueuedInfo.builder().level(Level.LEVEL_3).build())
                    .build());

                CompiledMethodsStatisticsDto dto = mapper.toStatisticsDto(CompiledMethodsInfo.of(List.of(method)));

                assertThat(dto.getCompilersCount()).isEmpty();
                assertThat(dto.getCompilationKindsCount()).isEmpty();
                assertThat(dto.getCompilationCount()).isEqualTo(1);
            }

            @Test
            void mixed_kinds_count_only_the_non_c2n_compilers() {
                CompiledMethodInfo method = CompiledMethodInfo.builder().build();
                method.addCompilation(CompilationEntry.builder()
                    .nmethod(NmethodInfo.builder()
                        .compiler(Compiler.C1)
                        .compilationKind(CompilationKind.OSR)
                        .build())
                    .build());
                method.addCompilation(CompilationEntry.builder()
                    .nmethod(NmethodInfo.builder()
                        .compiler(Compiler.C2)
                        .compilationKind(CompilationKind.C2N)
                        .build())
                    .build());
                method.addCompilation(CompilationEntry.builder()
                    .nmethod(NmethodInfo.builder()
                        .compiler(Compiler.C2)
                        .compilationKind(CompilationKind.OSR)
                        .build())
                    .build());

                CompiledMethodsStatisticsDto dto = mapper.toStatisticsDto(CompiledMethodsInfo.of(List.of(method)));

                assertThat(dto.getCompilersCount()).isEqualTo(Map.of(Compiler.C1, 1L, Compiler.C2, 1L));
                assertThat(dto.getCompilationKindsCount()).isEqualTo(Map.of(CompilationKind.OSR, 2L, CompilationKind.C2N, 1L));
                assertThat(dto.getCompilationCount()).isEqualTo(3);
            }
        }
    }
}

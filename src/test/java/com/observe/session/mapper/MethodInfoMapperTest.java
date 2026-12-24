package com.observe.session.mapper;

import com.observe.domain.compiled_methods.mapper.MethodInfoMapper;
import com.observe.domain.compiled_methods.model.*;
import com.observe.domain.compiled_methods.model.CompilationEntry.NmethodInfo;
import com.observe.domain.compiled_methods.model.CompilationEntry.QueuedInfo;
import com.observe.domain.compiled_methods.model.CompilationEntry.TaskDoneInfo;
import com.observe.domain.compiled_methods.model.CompilationEntry.TaskInfo;
import com.observe.domain.compiled_methods.model.Compiler;
import com.observe.domain.session.dto.methods.CompilationTimelineEntryDto;
import com.observe.domain.session.dto.methods.MethodInfoDto;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.*;

import static com.chrisnewland.jitwatch.core.JITWatchConstants.S_REASON_STALE_TASK;
import static org.assertj.core.api.Assertions.assertThat;

class MethodInfoMapperTest {

    private final MethodInfoMapper mapper = MethodInfoMapper.INSTANCE;

    @Nested
    @DisplayName("toDto")
    class ToDto {

        @Test
        void null_method_info_maps_to_null() {
            assertThat(mapper.toDto(null)).isNull();
        }

        @Test
        void method_id_is_stringified() {
            CompiledMethodInfo info = CompiledMethodInfo.builder()
                .memberName("bar")
                .build();

            MethodInfoDto dto = mapper.toDto(info);

            assertThat(dto.getMethodId()).isEqualTo(info.getMethodId().toString());
            assertThat(UUID.fromString(dto.getMethodId())).isEqualTo(info.getMethodId());
        }

        @Test
        void maps_all_scalar_fields() {
            CompiledMethodInfo info = CompiledMethodInfo.builder()
                .classSignature("Lcom/example/Foo;")
                .memberName("bar")
                .returnTypeName("int")
                .paramTypeNames(new String[]{"int", "java/lang/String"})
                .modifiers("public static")
                .constructor(true)
                .bytecodeSizeBytes(128)
                .bytecodeInstructionCount(42)
                .exceptionHandlerCount(2)
                .lineTableEntryCount(17)
                .firstSourceLine(10)
                .lastSourceLine(80)
                .build();

            MethodInfoDto dto = mapper.toDto(info);

            assertThat(dto.getMethodName()).isEqualTo("bar");
            assertThat(dto.getSignature()).isEqualTo("Lcom/example/Foo;");
            assertThat(dto.getReturnTypeName()).isEqualTo("int");
            assertThat(dto.getParamTypeNames()).containsExactly("int", "java/lang/String");
            assertThat(dto.getModifiers()).isEqualTo("public static");
            assertThat(dto.isConstructor()).isTrue();
            assertThat(dto.getBytecodeSizeBytes()).isEqualTo(128);
            assertThat(dto.getBytecodeInstructionCount()).isEqualTo(42);
            assertThat(dto.getExceptionHandlerCount()).isEqualTo(2);
            assertThat(dto.getLineTableEntryCount()).isEqualTo(17);
            assertThat(dto.getFirstSourceLine()).isEqualTo(10);
            assertThat(dto.getLastSourceLine()).isEqualTo(80);
        }

        @Test
        void absent_metrics_stay_null_and_are_not_coerced_to_zero() {
            CompiledMethodInfo info = CompiledMethodInfo.builder()
                .memberName("bar")
                .build();

            MethodInfoDto dto = mapper.toDto(info);

            assertThat(dto.getReturnTypeName()).isNull();
            assertThat(dto.getParamTypeNames()).isNull();
            assertThat(dto.getModifiers()).isNull();
            assertThat(dto.getBytecodeSizeBytes()).isNull();
            assertThat(dto.getBytecodeInstructionCount()).isNull();
            assertThat(dto.getExceptionHandlerCount()).isNull();
            assertThat(dto.getLineTableEntryCount()).isNull();
            assertThat(dto.getFirstSourceLine()).isNull();
            assertThat(dto.getLastSourceLine()).isNull();
            assertThat(dto.isConstructor()).isFalse();
        }

        @Test
        void empty_param_type_names_stay_empty_rather_than_null() {
            CompiledMethodInfo info = CompiledMethodInfo.builder()
                .paramTypeNames(new String[0])
                .build();

            MethodInfoDto dto = mapper.toDto(info);

            assertThat(dto.getParamTypeNames()).isNotNull();
            assertThat(dto.getParamTypeNames()).isEmpty();
        }

        @Test
        void default_compilations_map_to_empty_timeline() {
            MethodInfoDto dto = mapper.toDto(CompiledMethodInfo.builder().build());

            assertThat(dto.getCompilationTimelineEntries()).isNotNull();
            assertThat(dto.getCompilationTimelineEntries()).isEmpty();
        }

        @Test
        void compilations_are_mapped_in_order() {
            CompiledMethodInfo info = CompiledMethodInfo.builder().build();
            info.addCompilation(CompilationEntry.builder().compileId("1").build());
            info.addCompilation(CompilationEntry.builder().compileId("2").build());
            info.addCompilation(CompilationEntry.builder().compileId("3").build());

            MethodInfoDto dto = mapper.toDto(info);

            assertThat(dto.getCompilationTimelineEntries())
                .extracting(CompilationTimelineEntryDto::getCompileId)
                .containsExactly("1", "2", "3");
        }

        @Test
        void timeline_entries_carry_their_derived_flags() {
            CompiledMethodInfo info = CompiledMethodInfo.builder().build();
            info.addCompilation(CompilationEntry.builder()
                .compileId("failed")
                .task(TaskInfo.builder().failureReason(S_REASON_STALE_TASK).build())
                .taskDone(TaskDoneInfo.builder().success(false).build())
                .build());
            info.addCompilation(CompilationEntry.builder()
                .compileId("emitted")
                .taskDone(TaskDoneInfo.builder().success(true).build())
                .nmethod(NmethodInfo.builder().compiler(Compiler.C2).level(Level.LEVEL_4).build())
                .build());

            MethodInfoDto dto = mapper.toDto(info);

            assertThat(dto.getCompilationTimelineEntries()).hasSize(2);
            assertThat(dto.getCompilationTimelineEntries().get(0).isTaskFailed()).isTrue();
            assertThat(dto.getCompilationTimelineEntries().get(0).getNmethod()).isNull();
            assertThat(dto.getCompilationTimelineEntries().get(1).isTaskFailed()).isFalse();
            assertThat(dto.getCompilationTimelineEntries().get(1).getNmethod()).isNotNull();
        }

        @Test
        void dto_timeline_is_independent_of_the_unmodifiable_source_view() {
            CompiledMethodInfo info = CompiledMethodInfo.builder().build();
            info.addCompilation(CompilationEntry.builder().compileId("1").build());

            MethodInfoDto dto = mapper.toDto(info);
            dto.getCompilationTimelineEntries().clear();

            assertThat(dto.getCompilationTimelineEntries()).isEmpty();
            assertThat(info.getCompilationEntries()).hasSize(1);
        }

        @Test
        void null_compilation_entries_survive_as_null_timeline_elements() {
            CompilationEntry entry = CompilationEntry.builder()
                .compileId("1")
                .build();
            CompiledMethodInfo info = CompiledMethodInfo.builder()
                .compilations(CompiledMethodJson.writeCompilations(new ArrayList<>(Arrays.asList(null, entry))))
                .build();

            MethodInfoDto dto = mapper.toDto(info);

            assertThat(dto.getCompilationTimelineEntries()).hasSize(2);
            assertThat(dto.getCompilationTimelineEntries().get(0)).isNull();
            assertThat(dto.getCompilationTimelineEntries().get(1).getCompileId()).isEqualTo("1");
        }

        @Test
        void timeline_reflects_the_list_and_emitted_flag() {
            CompilationEntry emitted = CompilationEntry.builder()
                .compileId("1")
                .nmethod(NmethodInfo.builder().build())
                .build();
            CompiledMethodInfo info = CompiledMethodInfo.builder()
                .compilations(CompiledMethodJson.writeCompilations(new ArrayList<>(List.of(emitted))))
                .build();

            MethodInfoDto dto = mapper.toDto(info);

            assertThat(info.isEmitted()).isTrue();
            assertThat(dto.getCompilationTimelineEntries()).hasSize(1);
            assertThat(dto.getCompilationTimelineEntries().get(0).getNmethod()).isNotNull();
        }
    }

    @Nested
    @DisplayName("toTimelineEntryDto")
    class ToTimelineEntryDto {

        @Test
        void null_entry_maps_to_null() {
            assertThat(mapper.toTimelineEntryDto(null)).isNull();
        }

        @Test
        void test_empty_entry_mapping_into_info_object() {
            CompilationTimelineEntryDto dto = mapper.toTimelineEntryDto(CompilationEntry.builder().build());

            assertThat(dto.getCompileId()).isNull();
            assertThat(dto.getFailureReason()).isNull();
            assertThat(dto.isTaskFailed()).isFalse();
            assertThat(dto.getNmethod()).isNull();
            assertThat(dto.getQueued()).isNull();
            assertThat(dto.getTask()).isNull();
            assertThat(dto.getTaskDone()).isNull();
        }

        @Test
        void present_but_empty_sections_stay_present_with_null_fields() {
            CompilationEntry entry = CompilationEntry.builder()
                .queued(QueuedInfo.builder().build())
                .task(TaskInfo.builder().build())
                .taskDone(TaskDoneInfo.builder().build())
                .nmethod(NmethodInfo.builder().build())
                .build();

            CompilationTimelineEntryDto dto = mapper.toTimelineEntryDto(entry);

            assertThat(dto.getQueued()).isNotNull();
            assertThat(dto.getQueued().getAttributes()).isNull();
            assertThat(dto.getQueued().getStampMillis()).isNull();
            assertThat(dto.getQueued().getLevel()).isNull();

            assertThat(dto.getTask()).isNotNull();
            assertThat(dto.getTask().getCompiler()).isNull();
            assertThat(dto.getTask().getCompilationKind()).isNull();

            assertThat(dto.getTaskDone()).isNotNull();
            assertThat(dto.getTaskDone().getAttributes()).isNull();

            assertThat(dto.getNmethod()).isNotNull();
            assertThat(dto.getNmethod().getStampMillis()).isNull();

            assertThat(dto.isTaskFailed()).isFalse();
        }

        @Test
        void test_full_entry_mapping_into_info_object() {
            CompilationEntry entry = CompilationEntry.builder()
                .compileId("test_compile_id")
                .queued(QueuedInfo.builder()
                    .attributes(Map.of("key", "value"))
                    .stampMillis(1.2)
                    .level(Level.LEVEL_1)
                    .iicount(10_000L)
                    .build()
                )
                .task(TaskInfo.builder()
                    .attributes(Map.of("key1", "value1"))
                    .stampMillis(1.3)
                    .compiler(Compiler.C2)
                    .level(Level.LEVEL_2)
                    .compilationKind(CompilationKind.OSR)
                    .iicount(20_000L)
                    .failureReason(S_REASON_STALE_TASK)
                    .build())
                .taskDone(TaskDoneInfo.builder()
                    .attributes(Map.of("key2", "value2"))
                    .nativeSize(4096L)
                    .success(false)
                    .build())
                .nmethod(NmethodInfo.builder()
                    .attributes(Map.of("key3", "value3"))
                    .stampMillis(1.4)
                    .compiler(Compiler.C2)
                    .level(Level.LEVEL_3)
                    .compilationKind(CompilationKind.C2N)
                    .build())
                .build();

            CompilationTimelineEntryDto dto = mapper.toTimelineEntryDto(entry);

            assertThat(dto.getCompileId()).isEqualTo("test_compile_id");
            assertThat(dto.getFailureReason()).isEqualTo(S_REASON_STALE_TASK);
            assertThat(dto.isTaskFailed()).isTrue();

            assertThat(dto.getQueued()).isNotNull();
            assertThat(dto.getQueued().getAttributes()).containsExactlyEntriesOf(Map.of("key", "value"));
            assertThat(dto.getQueued().getLevel()).isEqualTo(Level.LEVEL_1);
            assertThat(dto.getQueued().getStampMillis()).isEqualTo(1.2);

            assertThat(dto.getTask()).isNotNull();
            assertThat(dto.getTask().getAttributes()).containsExactlyEntriesOf(Map.of("key1", "value1"));
            assertThat(dto.getTask().getStampMillis()).isEqualTo(1.3);
            assertThat(dto.getTask().getCompiler()).isEqualTo(Compiler.C2);
            assertThat(dto.getTask().getLevel()).isEqualTo(Level.LEVEL_2);
            assertThat(dto.getTask().getCompilationKind()).isEqualTo(CompilationKind.OSR);

            assertThat(dto.getTaskDone()).isNotNull();
            assertThat(dto.getTaskDone().getAttributes()).containsExactlyEntriesOf(Map.of("key2", "value2"));

            assertThat(dto.getNmethod()).isNotNull();
            assertThat(dto.getNmethod().getAttributes()).containsExactlyEntriesOf(Map.of("key3", "value3"));
            assertThat(dto.getNmethod().getStampMillis()).isEqualTo(1.4);
            assertThat(dto.getNmethod().getCompiler()).isEqualTo(Compiler.C2);
            assertThat(dto.getNmethod().getLevel()).isEqualTo(Level.LEVEL_3);
            assertThat(dto.getNmethod().getCompilationKind()).isEqualTo(CompilationKind.C2N);
        }

        @Test
        void additional_tags_are_mapped_to_their_hierarchical_dto_positions() {
            CompilationTagInfo queuedLeaf = new CompilationTagInfo("queued_leaf", Map.of("owner", "leaf"), List.of());
            CompilationTagInfo queuedTag = new CompilationTagInfo("queued_detail", Map.of("owner", "queued"), List.of(queuedLeaf));
            CompilationTagInfo taskTag = new CompilationTagInfo("task_detail", Map.of("owner", "task"), List.of());
            CompilationTagInfo doneTag = new CompilationTagInfo("done_detail", Map.of("owner", "done"), List.of());
            CompilationTagInfo nmethodTag = new CompilationTagInfo("nmethod_detail", Map.of("owner", "nmethod"), List.of());

            CompilationTimelineEntryDto dto = mapper.toTimelineEntryDto(CompilationEntry.builder()
                .queued(QueuedInfo.builder().additionalTags(List.of(queuedTag)).build())
                .task(TaskInfo.builder().additionalTags(List.of(taskTag)).build())
                .taskDone(TaskDoneInfo.builder().additionalTags(List.of(doneTag)).build())
                .nmethod(NmethodInfo.builder().additionalTags(List.of(nmethodTag)).build())
                .build());

            assertThat(dto.getQueued().getAdditionalTags()).containsExactly(queuedTag);
            assertThat(dto.getQueued().getAdditionalTags().get(0).children()).containsExactly(queuedLeaf);
            assertThat(dto.getTask().getAdditionalTags()).containsExactly(taskTag);
            assertThat(dto.getTaskDone().getAdditionalTags()).containsExactly(doneTag);
            assertThat(dto.getNmethod().getAdditionalTags()).containsExactly(nmethodTag);
        }

        @Test
        void each_section_is_mapped_independently() {
            CompilationTimelineEntryDto queuedOnly = mapper.toTimelineEntryDto(
                CompilationEntry.builder().queued(QueuedInfo.builder().stampMillis(1.0).build()).build());
            assertThat(queuedOnly.getQueued()).isNotNull();
            assertThat(queuedOnly.getTask()).isNull();
            assertThat(queuedOnly.getTaskDone()).isNull();
            assertThat(queuedOnly.getNmethod()).isNull();

            CompilationTimelineEntryDto taskOnly = mapper.toTimelineEntryDto(
                CompilationEntry.builder().task(TaskInfo.builder().stampMillis(1.1).build()).build());
            assertThat(taskOnly.getTask()).isNotNull();
            assertThat(taskOnly.getQueued()).isNull();
            assertThat(taskOnly.getTaskDone()).isNull();
            assertThat(taskOnly.getNmethod()).isNull();

            CompilationTimelineEntryDto doneOnly = mapper.toTimelineEntryDto(
                CompilationEntry.builder().taskDone(TaskDoneInfo.builder().success(true).build()).build());
            assertThat(doneOnly.getTaskDone()).isNotNull();
            assertThat(doneOnly.getQueued()).isNull();
            assertThat(doneOnly.getTask()).isNull();
            assertThat(doneOnly.getNmethod()).isNull();

            CompilationTimelineEntryDto nmethodOnly = mapper.toTimelineEntryDto(
                CompilationEntry.builder().nmethod(NmethodInfo.builder().stampMillis(1.2).build()).build());
            assertThat(nmethodOnly.getNmethod()).isNotNull();
            assertThat(nmethodOnly.getQueued()).isNull();
            assertThat(nmethodOnly.getTask()).isNull();
            assertThat(nmethodOnly.getTaskDone()).isNull();
        }

        @Test
        void timestamps_are_copied_without_rounding() {
            CompilationEntry entry = CompilationEntry.builder()
                .queued(QueuedInfo.builder().stampMillis(0.123456789).build())
                .task(TaskInfo.builder().stampMillis(1.000000001).build())
                .nmethod(NmethodInfo.builder().stampMillis(12345.678901234).build())
                .build();

            CompilationTimelineEntryDto dto = mapper.toTimelineEntryDto(entry);

            assertThat(dto.getQueued().getStampMillis()).isEqualTo(0.123456789);
            assertThat(dto.getTask().getStampMillis()).isEqualTo(1.000000001);
            assertThat(dto.getNmethod().getStampMillis()).isEqualTo(12345.678901234);
        }

        @Test
        void empty_attribute_maps_stay_empty_rather_than_null() {
            CompilationEntry entry = CompilationEntry.builder()
                .queued(QueuedInfo.builder().attributes(Map.of()).build())
                .task(TaskInfo.builder().attributes(Map.of()).build())
                .taskDone(TaskDoneInfo.builder().attributes(Map.of()).build())
                .nmethod(NmethodInfo.builder().attributes(Map.of()).build())
                .build();

            CompilationTimelineEntryDto dto = mapper.toTimelineEntryDto(entry);

            assertThat(dto.getQueued().getAttributes()).isEmpty();
            assertThat(dto.getTask().getAttributes()).isEmpty();
            assertThat(dto.getTaskDone().getAttributes()).isEmpty();
            assertThat(dto.getNmethod().getAttributes()).isEmpty();
        }

        @Test
        void attribute_maps_keep_every_entry_including_null_values() {
            Map<String, String> attributes = new LinkedHashMap<>();
            attributes.put("compile_id", "42");
            attributes.put("bytes", "128");
            attributes.put("osr_bci", null);

            CompilationEntry entry = CompilationEntry.builder()
                .task(TaskInfo.builder().attributes(attributes).build())
                .build();

            CompilationTimelineEntryDto dto = mapper.toTimelineEntryDto(entry);

            assertThat(dto.getTask().getAttributes()).containsExactlyInAnyOrderEntriesOf(attributes);
        }

        @ParameterizedTest
        @EnumSource(Level.class)
        void every_level_round_trips(Level level) {
            CompilationEntry entry = CompilationEntry.builder()
                .queued(QueuedInfo.builder().level(level).build())
                .task(TaskInfo.builder().level(level).build())
                .nmethod(NmethodInfo.builder().level(level).build())
                .build();

            CompilationTimelineEntryDto dto = mapper.toTimelineEntryDto(entry);

            assertThat(dto.getQueued().getLevel()).isEqualTo(level);
            assertThat(dto.getTask().getLevel()).isEqualTo(level);
            assertThat(dto.getNmethod().getLevel()).isEqualTo(level);
        }

        @ParameterizedTest
        @EnumSource(Compiler.class)
        void every_compiler_round_trips(Compiler compiler) {
            CompilationEntry entry = CompilationEntry.builder()
                .task(TaskInfo.builder().compiler(compiler).build())
                .nmethod(NmethodInfo.builder().compiler(compiler).build())
                .build();

            CompilationTimelineEntryDto dto = mapper.toTimelineEntryDto(entry);

            assertThat(dto.getTask().getCompiler()).isEqualTo(compiler);
            assertThat(dto.getNmethod().getCompiler()).isEqualTo(compiler);
        }

        @ParameterizedTest
        @EnumSource(CompilationKind.class)
        void every_compilation_kind_round_trips(CompilationKind kind) {
            CompilationEntry entry = CompilationEntry.builder()
                .task(TaskInfo.builder().compilationKind(kind).build())
                .nmethod(NmethodInfo.builder().compilationKind(kind).build())
                .build();

            CompilationTimelineEntryDto dto = mapper.toTimelineEntryDto(entry);

            assertThat(dto.getTask().getCompilationKind()).isEqualTo(kind);
            assertThat(dto.getNmethod().getCompilationKind()).isEqualTo(kind);
        }

        @Nested
        @DisplayName("taskFailed")
        class TaskFailedFlag {

            @Test
            void false_when_task_never_finished() {
                CompilationEntry entry = CompilationEntry.builder()
                    .task(TaskInfo.builder().compiler(Compiler.C2).build())
                    .build();

                CompilationTimelineEntryDto dto = mapper.toTimelineEntryDto(entry);

                assertThat(dto.isTaskFailed()).isFalse();
            }

            @ParameterizedTest(name = "success={0} -> taskFailed={1}")
            @CsvSource(value = {"NULL, false", "true, false", "false, true"}, nullValues = "NULL")
            void derived_only_from_task_done_success(Boolean success, boolean expected) {
                CompilationEntry entry = CompilationEntry.builder()
                    .taskDone(TaskDoneInfo.builder().success(success).build())
                    .build();

                CompilationTimelineEntryDto dto = mapper.toTimelineEntryDto(entry);

                assertThat(dto.isTaskFailed()).isEqualTo(expected);
            }

            @Test
            void successful_compilation_is_not_flagged_as_failed() {
                CompilationEntry entry = CompilationEntry.builder()
                    .taskDone(TaskDoneInfo.builder().success(true).nativeSize(2048L).build())
                    .nmethod(NmethodInfo.builder().compiler(Compiler.C2).build())
                    .build();

                CompilationTimelineEntryDto dto = mapper.toTimelineEntryDto(entry);

                assertThat(dto.isTaskFailed()).isFalse();
                assertThat(dto.getNmethod()).isNotNull();
            }
        }

        @Nested
        @DisplayName("failureReason")
        class StaleFlag {

            @Test
            void true_for_the_jitwatch_stale_reason() {
                CompilationEntry entry = CompilationEntry.builder()
                    .task(TaskInfo.builder().failureReason(S_REASON_STALE_TASK).build())
                    .build();

                CompilationTimelineEntryDto dto = mapper.toTimelineEntryDto(entry);

                assertThat(dto.getFailureReason()).isEqualTo(S_REASON_STALE_TASK);
            }

            @ParameterizedTest
            @ValueSource(strings = {"", " ", "compilation failed", "STALE TASK", "stale task "})
            void false_for_any_other_reason(String reason) {
                CompilationEntry entry = CompilationEntry.builder()
                    .task(TaskInfo.builder().failureReason(reason).build())
                    .build();

                CompilationTimelineEntryDto dto = mapper.toTimelineEntryDto(entry);

                assertThat(dto.getFailureReason()).isEqualTo(reason);
            }

            @Test
            void failure_reason_comes_from_task_only() {
                CompilationEntry entry = CompilationEntry.builder()
                    .queued(QueuedInfo.builder().build())
                    .taskDone(TaskDoneInfo.builder().success(false).build())
                    .nmethod(NmethodInfo.builder().build())
                    .build();

                CompilationTimelineEntryDto dto = mapper.toTimelineEntryDto(entry);

                assertThat(dto.getFailureReason()).isNull();
                assertThat(dto.isTaskFailed()).isTrue();
            }
        }

        @Nested
        @DisplayName("emitted")
        class EmittedFlag {

            @Test
            void false_when_nmethod_absent_even_if_task_finished() {
                CompilationEntry entry = CompilationEntry.builder()
                    .queued(QueuedInfo.builder().stampMillis(1.0).build())
                    .task(TaskInfo.builder().stampMillis(1.1).build())
                    .taskDone(TaskDoneInfo.builder().success(true).build())
                    .build();

                CompilationTimelineEntryDto dto = mapper.toTimelineEntryDto(entry);

                assertThat(dto.getNmethod()).isNull();
            }
        }
    }

    @Nested
    @DisplayName("toQueuedInfoDto")
    class ToQueuedInfoDto {

        @Test
        void null_source_maps_to_null() {
            assertThat(mapper.toQueuedInfoDto(null)).isNull();
        }

        @Test
        void maps_all_exposed_fields() {
            QueuedInfo queued = QueuedInfo.builder()
                .attributes(Map.of("key", "value"))
                .stampMillis(1.2)
                .level(Level.LEVEL_1)
                .iicount(10_000L)
                .build();

            CompilationTimelineEntryDto.QueuedInfoDto dto = mapper.toQueuedInfoDto(queued);

            assertThat(dto.getAttributes()).containsExactlyEntriesOf(Map.of("key", "value"));
            assertThat(dto.getStampMillis()).isEqualTo(1.2);
            assertThat(dto.getLevel()).isEqualTo(Level.LEVEL_1);
        }
    }

    @Nested
    @DisplayName("toTaskInfoDto")
    class ToTaskInfoDto {

        @Test
        void null_source_maps_to_null() {
            assertThat(mapper.toTaskInfoDto(null)).isNull();
        }

        @Test
        void maps_all_exposed_fields() {
            TaskInfo task = TaskInfo.builder()
                .attributes(Map.of("key1", "value1"))
                .stampMillis(1.3)
                .compiler(Compiler.C2)
                .level(Level.LEVEL_2)
                .compilationKind(CompilationKind.OSR)
                .iicount(20_000L)
                .failureReason(S_REASON_STALE_TASK)
                .build();

            CompilationTimelineEntryDto.TaskInfoDto dto = mapper.toTaskInfoDto(task);

            assertThat(dto.getAttributes()).containsExactlyEntriesOf(Map.of("key1", "value1"));
            assertThat(dto.getStampMillis()).isEqualTo(1.3);
            assertThat(dto.getCompiler()).isEqualTo(Compiler.C2);
            assertThat(dto.getLevel()).isEqualTo(Level.LEVEL_2);
            assertThat(dto.getCompilationKind()).isEqualTo(CompilationKind.OSR);
        }

        @Test
        void uncommon_traps_are_mapped_to_dto() {
            TaskInfo task = TaskInfo.builder()
                .attributes(Map.of("key1", "value1"))
                .uncommonTraps(List.of(
                    new UncommonTrapInfo(10, Map.of("reason", "class_check")),
                    new UncommonTrapInfo(20, Map.of("reason", "null_check"))
                ))
                .build();

            CompilationTimelineEntryDto.TaskInfoDto dto = mapper.toTaskInfoDto(task);

            assertThat(dto.getUncommonTraps()).hasSize(2);
            assertThat(dto.getUncommonTraps().get(0).bci()).isEqualTo(10);
            assertThat(dto.getUncommonTraps().get(0).attributes()).containsEntry("reason", "class_check");
            assertThat(dto.getUncommonTraps().get(1).bci()).isEqualTo(20);
            assertThat(dto.getUncommonTraps().get(1).attributes()).containsEntry("reason", "null_check");
        }

        @Test
        void uncommon_traps_default_to_empty_when_not_set_on_source() {
            TaskInfo task = TaskInfo.builder()
                .attributes(Map.of("key1", "value1"))
                .build();

            CompilationTimelineEntryDto.TaskInfoDto dto = mapper.toTaskInfoDto(task);

            assertThat(dto.getUncommonTraps()).isNotNull();
            assertThat(dto.getUncommonTraps()).isEmpty();
        }
    }

    @Nested
    @DisplayName("toTaskDoneInfoDto")
    class ToTaskDoneInfoDto {

        @Test
        void null_source_maps_to_null() {
            assertThat(mapper.toTaskDoneInfoDto(null)).isNull();
        }

        @Test
        void maps_all_exposed_fields() {
            TaskDoneInfo taskDone = TaskDoneInfo.builder()
                .attributes(Map.of("key2", "value2"))
                .stampMillis(0.112)
                .success(false)
                .nativeSize(4096L)
                .build();

            CompilationTimelineEntryDto.TaskDoneInfoDto dto = mapper.toTaskDoneInfoDto(taskDone);

            assertThat(dto.getAttributes()).containsExactlyEntriesOf(Map.of("key2", "value2"));
            assertThat(dto.getStampMillis()).isEqualTo(0.112);
        }
    }

    @Nested
    @DisplayName("toNmethodInfoDto")
    class ToNmethodInfoDto {

        @Test
        void null_source_maps_to_null() {
            assertThat(mapper.toNmethodInfoDto(null)).isNull();
        }

        @Test
        void maps_all_exposed_fields() {
            NmethodInfo nmethod = NmethodInfo.builder()
                .attributes(Map.of("key3", "value3"))
                .stampMillis(1.4)
                .compiler(Compiler.C2)
                .level(Level.LEVEL_3)
                .compilationKind(CompilationKind.C2N)
                .build();

            CompilationTimelineEntryDto.NmethodInfoDto dto = mapper.toNmethodInfoDto(nmethod);

            assertThat(dto.getAttributes()).containsExactlyEntriesOf(Map.of("key3", "value3"));
            assertThat(dto.getStampMillis()).isEqualTo(1.4);
            assertThat(dto.getCompiler()).isEqualTo(Compiler.C2);
            assertThat(dto.getLevel()).isEqualTo(Level.LEVEL_3);
            assertThat(dto.getCompilationKind()).isEqualTo(CompilationKind.C2N);
        }
    }
}
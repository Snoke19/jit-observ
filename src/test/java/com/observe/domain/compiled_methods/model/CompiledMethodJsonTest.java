package com.observe.domain.compiled_methods.model;

import com.observe.domain.compiled_methods.mapper.MethodInfoMapper;
import com.observe.domain.session.dto.methods.CompilationTimelineEntryDto;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class CompiledMethodJsonTest {

    private static CompilationEntry emitted(String compileId, String bytes) {
        return CompilationEntry.builder()
            .compileId(compileId)
            .nmethod(CompilationEntry.NmethodInfo.builder()
                .attributes(Map.of("bytes", bytes))
                .build())
            .build();
    }

    private static CompilationEntry failed(String compileId) {
        return CompilationEntry.builder()
            .compileId(compileId)
            .task(CompilationEntry.TaskInfo.builder().failureReason("stale task").build())
            .build();
    }

    @Test
    void readLastEmittedCompilation_returns_null_for_empty_input() {
        assertThat(CompiledMethodJson.readLastEmittedCompilation(null)).isNull();
        assertThat(CompiledMethodJson.readLastEmittedCompilation("  ")).isNull();
        assertThat(CompiledMethodJson.readLastEmittedCompilation("[]")).isNull();
    }

    @Test
    void readLastEmittedCompilation_returns_null_when_no_entry_was_emitted() {
        String json = CompiledMethodJson.writeCompilations(List.of(failed("1"), failed("2")));

        assertThat(CompiledMethodJson.readLastEmittedCompilation(json)).isNull();
    }

    @Test
    void readLastEmittedCompilation_returns_last_emitted_entry_skipping_trailing_failures() {
        String json = CompiledMethodJson.writeCompilations(List.of(
            emitted("1", "60"),
            emitted("2", "80"),
            failed("3")
        ));

        CompilationEntry last = CompiledMethodJson.readLastEmittedCompilation(json);

        assertThat(last).isNotNull();
        assertThat(last.getCompileId()).isEqualTo("2");
        assertThat(last.getNmethod().getAttributes().get("bytes")).isEqualTo("80");
    }

    @Test
    void readLastEmittedCompilation_fails_on_malformed_json() {
        assertThatThrownBy(() -> CompiledMethodJson.readLastEmittedCompilation("[{\"compileId\":\"1\""))
            .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void readCompilations_legacy_json_without_uncommonTraps_yields_empty_list() {
        // Legacy JSON written before uncommonTraps existed on TaskInfo.
        String legacyJson = "[{\"compileId\":\"42\",\"task\":{\"attributes\":{},\"stampMillis\":2600.0,\"compiler\":\"C2\",\"level\":\"LEVEL_4\",\"compilationKind\":\"OSR\"}}]";

        List<CompilationEntry> entries = CompiledMethodJson.readCompilations(legacyJson);

        assertThat(entries).hasSize(1);
        CompilationEntry.TaskInfo task = entries.get(0).getTask();
        assertThat(task).isNotNull();
        assertThat(task.getUncommonTraps()).isNotNull();
        assertThat(task.getUncommonTraps()).isEmpty();
    }

    @Test
    void readCompilations_legacy_json_dto_mapping_exposes_empty_array() {
        String legacyJson = "[{\"compileId\":\"42\",\"task\":{\"attributes\":{},\"stampMillis\":2600.0,\"compiler\":\"C2\",\"level\":\"LEVEL_4\",\"compilationKind\":\"OSR\"}}]";

        List<CompilationEntry> entries = CompiledMethodJson.readCompilations(legacyJson);
        CompilationTimelineEntryDto dto = MethodInfoMapper.INSTANCE.toTimelineEntryDto(entries.get(0));

        assertThat(dto.getTask()).isNotNull();
        assertThat(dto.getTask().getUncommonTraps()).isNotNull();
        assertThat(dto.getTask().getUncommonTraps()).isEmpty();
        assertThat(dto.getTask().getAdditionalTags()).isNotNull();
        assertThat(dto.getTask().getAdditionalTags()).isEmpty();
    }

    @Test
    void writeCompilations_round_trip_preserves_uncommonTraps() {
        CompilationEntry entry = CompilationEntry.builder()
            .compileId("42")
            .task(CompilationEntry.TaskInfo.builder()
                .attributes(Map.of("compile_id", "42"))
                .uncommonTraps(List.of(
                    new UncommonTrapInfo(10, Map.of("reason", "class_check", "action", "maybe_recompile")),
                    new UncommonTrapInfo(20, Map.of("reason", "null_check"))
                ))
                .build())
            .build();

        String json = CompiledMethodJson.writeCompilations(List.of(entry));
        List<CompilationEntry> read = CompiledMethodJson.readCompilations(json);

        assertThat(read).hasSize(1);
        List<UncommonTrapInfo> traps = read.get(0).getTask().getUncommonTraps();
        assertThat(traps).hasSize(2);
        assertThat(traps.get(0).bci()).isEqualTo(10);
        assertThat(traps.get(0).attributes()).containsEntry("reason", "class_check").containsEntry("action", "maybe_recompile");
        assertThat(traps.get(1).bci()).isEqualTo(20);
        assertThat(traps.get(1).attributes()).containsEntry("reason", "null_check");
    }

    @Test
    void writeCompilations_omits_entry_level_additionalTags() {
        CompilationEntry entry = CompilationEntry.builder().compileId("42").build();

        String json = CompiledMethodJson.writeCompilations(List.of(entry));

        assertThat(json).doesNotContain("additionalTags");
        assertThat(CompiledMethodJson.readCompilations(json)).hasSize(1);
    }

    @Test
    void writeCompilations_round_trip_preserves_hierarchical_additionalTags() {
        CompilationTagInfo queuedLeaf = new CompilationTagInfo("queued_leaf", Map.of("owner", "leaf"), List.of());
        CompilationTagInfo queuedTag = new CompilationTagInfo("queued_detail", Map.of("owner", "queued"), List.of(queuedLeaf));
        CompilationTagInfo taskTag = new CompilationTagInfo("task_detail", Map.of("owner", "task"), List.of());
        CompilationTagInfo doneTag = new CompilationTagInfo("done_detail", Map.of("owner", "done"), List.of());
        CompilationTagInfo nmethodTag = new CompilationTagInfo("nmethod_detail", Map.of("owner", "nmethod"), List.of());
        CompilationEntry entry = CompilationEntry.builder()
            .compileId("42")
            .queued(CompilationEntry.QueuedInfo.builder().additionalTags(List.of(queuedTag)).build())
            .task(CompilationEntry.TaskInfo.builder().additionalTags(List.of(taskTag)).build())
            .taskDone(CompilationEntry.TaskDoneInfo.builder().additionalTags(List.of(doneTag)).build())
            .nmethod(CompilationEntry.NmethodInfo.builder().additionalTags(List.of(nmethodTag)).build())
            .build();

        List<CompilationEntry> read = CompiledMethodJson.readCompilations(
            CompiledMethodJson.writeCompilations(List.of(entry)));

        assertThat(read).hasSize(1);
        assertThat(read.get(0).getQueued().getAdditionalTags()).containsExactly(queuedTag);
        assertThat(read.get(0).getQueued().getAdditionalTags().get(0).children()).containsExactly(queuedLeaf);
        assertThat(read.get(0).getTask().getAdditionalTags()).containsExactly(taskTag);
        assertThat(read.get(0).getTaskDone().getAdditionalTags()).containsExactly(doneTag);
        assertThat(read.get(0).getNmethod().getAdditionalTags()).containsExactly(nmethodTag);
    }

    @Test
    void readCompilations_legacy_tag_without_children_yields_empty_children() {
        String legacyJson = "[{\"compileId\":\"42\",\"queued\":{\"additionalTags\":[{\"tagName\":\"queued_detail\",\"attributes\":{}}]}}]";

        CompilationEntry entry = CompiledMethodJson.readCompilations(legacyJson).get(0);

        assertThat(entry.getQueued().getAdditionalTags().get(0).children()).isEmpty();
    }

    @Test
    void readCompilations_legacy_json_without_nested_additionalTags_yields_empty_lists() {
        String legacyJson = "[{\"compileId\":\"42\",\"queued\":{},\"task\":{},\"taskDone\":{},\"nmethod\":{}}]";

        CompilationEntry entry = CompiledMethodJson.readCompilations(legacyJson).get(0);

        assertThat(entry.getQueued().getAdditionalTags()).isEmpty();
        assertThat(entry.getTask().getAdditionalTags()).isEmpty();
        assertThat(entry.getTaskDone().getAdditionalTags()).isEmpty();
        assertThat(entry.getNmethod().getAdditionalTags()).isEmpty();
    }

    @Test
    void readCompilations_legacy_json_without_additionalTags_yields_empty_list() {
        List<CompilationEntry> entries = CompiledMethodJson.readCompilations("[{\"compileId\":\"42\"}]");

        assertThat(entries).hasSize(1);
    }

    @Test
    void writeCompilations_round_trip_preserves_empty_uncommonTraps() {
        CompilationEntry entry = CompilationEntry.builder()
            .compileId("42")
            .task(CompilationEntry.TaskInfo.builder()
                .attributes(Map.of("compile_id", "42"))
                .uncommonTraps(List.of())
                .build())
            .build();

        String json = CompiledMethodJson.writeCompilations(List.of(entry));
        List<CompilationEntry> read = CompiledMethodJson.readCompilations(json);

        assertThat(read).hasSize(1);
        assertThat(read.get(0).getTask().getUncommonTraps()).isNotNull();
        assertThat(read.get(0).getTask().getUncommonTraps()).isEmpty();
    }
}

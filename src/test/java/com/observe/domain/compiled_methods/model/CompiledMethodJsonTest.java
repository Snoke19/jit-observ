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

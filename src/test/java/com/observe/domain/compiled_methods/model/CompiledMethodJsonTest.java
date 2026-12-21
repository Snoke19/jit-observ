package com.observe.domain.compiled_methods.model;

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
}

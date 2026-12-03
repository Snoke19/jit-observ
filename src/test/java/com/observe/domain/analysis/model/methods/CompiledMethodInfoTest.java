package com.observe.domain.analysis.model.methods;

import com.observe.domain.analysis.mapper.MethodsGeneralMapper;
import com.observe.domain.session.dto.MethodDto;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class CompiledMethodInfoTest {

    private static CompilationEntry attempt(String compileId, Double queued, Double start, Double emitted) {
        return CompilationEntry.builder()
            .compileId(compileId)
            .tags(CompilationEntry.CompilationTags.builder()
                .taskQueued(tag("task_queued", queued))
                .task(tag("task", start))
                .nmethod(tag("nmethod", emitted))
                .build())
            .build();
    }

    private static CompilationEntry.TagData tag(String name, Double stamp) {
        return CompilationEntry.TagData.builder()
            .tagName(name)
            .stampSeconds(stamp)
            .build();
    }

    @Test
    void last_compilation_is_last_attempt_in_log_order() {
        CompiledMethodInfo method = CompiledMethodInfo.builder()
            .memberName("run")
            .build();
        CompilationEntry first = attempt("1", 1.0, 2.0, 3.0);
        CompilationEntry last = attempt("2", 4.0, 5.0, 6.0);
        method.addCompilation(first);
        method.addCompilation(last);

        assertThat(method.lastCompilation()).isSameAs(last);
        assertThat(method.getLastCompileId()).isEqualTo("2");
    }

    @Test
    void last_attempt_is_selected_even_when_its_timestamps_are_missing_and_mapped_to_summary() {
        CompiledMethodInfo method = CompiledMethodInfo.builder()
            .memberName("run")
            .build();
        method.addCompilation(attempt("1", 1.0, 2.0, 3.0));
        CompilationEntry last = attempt("2", null, null, null);
        method.addCompilation(last);

        MethodDto summary = MethodsGeneralMapper.INSTANCE.toMethodDto(method);

        assertThat(method.lastCompilation()).isSameAs(last);
        assertThat(summary.getCompileId()).isEqualTo("2");
        assertThat(summary.getQueuedSeconds()).isNull();
        assertThat(summary.getCompileStartSeconds()).isNull();
        assertThat(summary.getMethodEmitSeconds()).isNull();
    }

    @Test
    void empty_compilation_history_has_no_last_attempt_or_derived_values() {
        CompiledMethodInfo method = CompiledMethodInfo.builder()
            .memberName("run")
            .build();

        assertThat(method.lastCompilation()).isNull();
        assertThat(method.getLastCompileId()).isNull();
        assertThat(method.getLastCompiler()).isNull();
        assertThat(method.getLastQueuedSeconds()).isNull();
        assertThat(method.getLastCompileStartSeconds()).isNull();
        assertThat(method.getLastCompileEmitSeconds()).isNull();
    }
}

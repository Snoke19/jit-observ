package com.observe.infrastructure.jitlog.parser;

import com.observe.domain.compiled_methods.model.Compiler;
import com.observe.domain.compiled_methods.model.Level;
import com.observe.domain.jitlog.CompilationTimelineEvent;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.data.Offset.offset;

class AnalysisReportAssemblerCompilationTimelineTest {

    @TempDir
    Path tempDir;

    @Test
    void maps_real_compilation_events_to_timeline_entries() throws Exception {
        String body = """
            <task_queued compile_id='1' method='java.lang.String hashCode ()I' bytes='60' count='1' iicount='1' level='3' stamp='0.100'/>
            <nmethod compile_id='1' compiler='c1' level='3' size='264' entry='0x1' address='0x1' method='java.lang.String hashCode ()I' bytes='60' count='1' iicount='1' stamp='0.110'/>
            <task_queued compile_id='2' method='java.lang.Integer toString (I)Ljava/lang/String;' bytes='25' count='1' iicount='1' level='3' stamp='0.120'/>
            """;

        List<CompilationTimelineEvent> timeline =
            ParserTestLog.assemble(tempDir, ParserTestLog.wrap(body)).report().getCompilationTimeline();

        assertThat(timeline).extracting(CompilationTimelineEvent::getType)
            .containsExactly(
                CompilationTimelineEvent.Type.QUEUE,
                CompilationTimelineEvent.Type.NMETHOD,
                CompilationTimelineEvent.Type.QUEUE);
        assertThat(timeline).extracting(CompilationTimelineEvent::getCompileId)
            .containsExactly("1", "1", "2");
        assertThat(timeline.get(0).getTimestampMillis()).isCloseTo(100.0, offset(0.00001));
        assertThat(timeline.get(1).getTimestampMillis()).isCloseTo(110.0, offset(0.00001));
        assertThat(timeline.get(2).getTimestampMillis()).isCloseTo(120.0, offset(0.00001));
        assertThat(timeline.get(0).getCompiler()).isNull();
        assertThat(timeline.get(1).getCompiler()).isEqualTo(Compiler.C1);
        assertThat(timeline.get(1).getLevel()).isEqualTo(Level.LEVEL_3);
        assertThat(timeline.get(0).getMethod()).isNotNull();
        assertThat(timeline.get(0).getMethod().getMethodName()).isEqualTo("hashCode");
    }

    @Test
    void returns_empty_timeline_for_a_log_without_compilation_events() throws Exception {
        String body = """
            <vm_arguments>
            <command>
            com.observe.demo.Test
            </command>
            </vm_arguments>
            """;

        assertThat(ParserTestLog.assemble(tempDir, ParserTestLog.wrap(body))
            .report().getCompilationTimeline()).isEmpty();
    }
}

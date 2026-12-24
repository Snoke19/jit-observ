package com.observe.domain.analysis.report;

import com.chrisnewland.jitwatch.model.Tag;
import com.chrisnewland.jitwatch.parser.ILogParser;
import com.observe.domain.analysis.report.deoptimization.DeoptimizationInfo;
import com.observe.domain.jitlog.extract.CompiledMethodsExtractor;
import com.observe.domain.jitlog.parser.JitLogFormat;
import com.observe.domain.jitlog.parser.JitLogParserFactory;
import com.observe.domain.jitlog.parser.ParseCollector;
import org.junit.jupiter.api.Test;

import java.io.File;
import java.util.List;
import java.util.Objects;

import static org.assertj.core.api.Assertions.assertThat;

class DeoptimizationExtractionIntegrationTest {

    @Test
    void real_parser_captures_runtime_deoptimization_events_separately_from_compilation_metadata() throws Exception {
        ParseCollector collected = new ParseCollector();
        ILogParser parser = JitLogParserFactory.create(JitLogFormat.HOTSPOT, collected);
        File log = new File(Objects.requireNonNull(
            getClass().getResource("/hotspot-runtime-deoptimization.log")).toURI());

        parser.processLogFile(log, collected);

        assertThat(collected.runtimeDeoptimizationTags())
            .extracting(Tag::getName)
            .containsExactly(
                "uncommon_trap",
                "make_not_entrant",
                "dependency_failed",
                "dependency_failed",
                "make_not_entrant"
            );

        List<DeoptimizationInfo> events = AnalysisReportFactory.builder()
            .compiledMethodsExtractor(new CompiledMethodsExtractor(parser))
            .collected(collected)
            .build()
            .analysisReport()
            .getDeoptimizationTimeline();

        assertThat(events).hasSize(5);
        assertThat(events).extracting(DeoptimizationInfo::type).containsExactly(
            DeoptimizationInfo.Type.UNCOMMON_TRAP,
            DeoptimizationInfo.Type.MAKE_NOT_ENTRANT,
            DeoptimizationInfo.Type.DEPENDENCY_FAILED,
            DeoptimizationInfo.Type.DEPENDENCY_FAILED,
            DeoptimizationInfo.Type.MAKE_NOT_ENTRANT
        );
        assertThat(events).allSatisfy(event -> assertThat(event.timestampMillis()).isEqualTo(75.0));

        DeoptimizationInfo trap = events.get(0);
        assertThat(trap.compileId()).isEqualTo("23");
        assertThat(trap.reason()).isEqualTo("unstable_if");
        assertThat(trap.action()).isEqualTo("reinterpret");
        assertThat(trap.bci()).isEqualTo(15);
        assertThat(trap.method()).isEqualTo("DeoptProbe main ([Ljava/lang/String;)V");
        assertThat(trap.attributes())
            .containsEntry("thread", "25952")
            .containsEntry("debug_id", "0")
            .containsEntry("compile_kind", "osr");

        DeoptimizationInfo firstInvalidation = events.get(1);
        assertThat(firstInvalidation.compileId()).isEqualTo("23");
        assertThat(firstInvalidation.method()).contains("DeoptProbe");
        assertThat(firstInvalidation.bci()).isNull();
        assertThat(firstInvalidation.reason()).isNull();

        assertThat(events.get(2).compileId()).isNull();
        assertThat(events.get(2).method()).isNull();
        assertThat(events.get(2).attributes())
            .containsEntry("type", "unique_concrete_method_4")
            .containsEntry("ctxk", "DeoptProbe$A")
            .containsEntry("witness", "DeoptProbe$B");
        assertThat(events.get(3)).isEqualTo(events.get(2));

        DeoptimizationInfo secondInvalidation = events.get(4);
        assertThat(secondInvalidation.compileId()).isEqualTo("22");
        assertThat(secondInvalidation.method()).contains("call");
    }
}

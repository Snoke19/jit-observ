package com.observe.infrastructure.jitlog.parser;

import com.observe.domain.jitlog.CodeCacheEvent;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;

class AnalysisReportAssemblerCodeCacheEventsTest {

    @TempDir
    Path tempDir;

    @Test
    void extracts_and_sorts_code_cache_events_from_a_real_log() throws Exception {
        String body = """
            <code_cache_full stamp='0.300'/>
            <sweeper stamp='0.200'/>
            """;

        assertThat(ParserTestLog.assemble(tempDir, ParserTestLog.wrap(body))
            .report().getCodeCacheEvents())
            .containsExactly(
                new CodeCacheEvent(CodeCacheEvent.Type.SWEEPER, 200.0, 0L),
                new CodeCacheEvent(CodeCacheEvent.Type.CACHE_FULL, 300.0, 0L));
    }

    @Test
    void returns_empty_code_cache_events_for_a_log_without_them() throws Exception {
        String body = """
            <vm_arguments>
            <command>
            com.observe.demo.Test
            </command>
            </vm_arguments>
            """;

        assertThat(ParserTestLog.assemble(tempDir, ParserTestLog.wrap(body))
            .report().getCodeCacheEvents()).isEmpty();
    }
}

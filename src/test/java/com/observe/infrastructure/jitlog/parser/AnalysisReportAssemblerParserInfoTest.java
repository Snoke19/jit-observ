package com.observe.infrastructure.jitlog.parser;

import com.observe.domain.jitlog.JitLogFormat;
import com.observe.domain.jitlog.ParserInfo;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;

class AnalysisReportAssemblerParserInfoTest {

    @TempDir
    Path tempDir;

    @Test
    void builds_parser_info_from_a_real_parsed_log() throws Exception {
        Path classes = Files.createDirectories(tempDir.resolve("classes"));
        String body = """
            <vm_arguments>
            <args>
            -XX:+UnlockDiagnosticVMOptions -XX:+LogCompilation -Dsecret=value
            </args>
            <command>
            com.observe.demo.Test
            </command>
            <properties>
            java.class.path=__CLASSES__
            </properties>
            </vm_arguments>
            <task_queued compile_id='1' method='java.lang.String hashCode ()I' bytes='60' count='1' iicount='1' level='3' stamp='0.100'/>
            <nmethod compile_id='1' level='3' size='264' entry='0x1' address='0x1' method='java.lang.String hashCode ()I' bytes='60' count='1' iicount='1' stamp='0.110'/>
            """.replace("__CLASSES__", classes.toString());

        ParserInfo info = ParserTestLog.assemble(tempDir, ParserTestLog.wrap(body))
            .report().getParserInfo();

        assertThat(info.getLogFile()).isEqualTo("hotspot.log");
        assertThat(info.getLogFormat()).isEqualTo(JitLogFormat.HOTSPOT.displayName());
        assertThat(info.getMainClass()).isEqualTo("com.observe.demo.Test");
        assertThat(info.getBaseTimestamp()).isEqualTo(1_791_305_269_617L);
        assertThat(info.isParseCompleted()).isTrue();
        assertThat(info.getParseErrors()).isEmpty();
        assertThat(info.getWarnings()).anyMatch(warning -> warning.contains("Missing Compiler attribute"));
        assertThat(info.getParserMessages()).anyMatch(message -> message.startsWith("Adding configured classpath:"));
        assertThat(info.getModelClassesCount()).isPositive();
        assertThat(info.getLoggedClassLocationsCount()).isEqualTo(1);
    }
}

package com.observe.infrastructure.jitlog.extract.info;

import com.observe.domain.jitlog.extract.info.ParserInfo;
import com.observe.domain.jitlog.parser.JitLogFormat;
import com.observe.infrastructure.jitlog.extract.info.records.SessionMetadata;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;

class HeaderInfoExtractorTest {

    @TempDir
    Path tempDir;

    private ParserInfo extract(String vmVersionBlock) throws Exception {
        Path logFile = Files.writeString(tempDir.resolve("hotspot.log"), """
            <?xml version='1.0' encoding='UTF-8'?>
            <hotspot_log version='160 1' process='1' time_ms='1791305269617'>
            %s
            </hotspot_log>
            """.formatted(vmVersionBlock));

        ParserInfo info = new ParserInfo();
        new HeaderInfoExtractor(logFile, new SessionMetadata("hotspot.log", JitLogFormat.HOTSPOT)).extract(info);
        return info;
    }

    @Test
    void test_empty_log() throws Exception {
        ParserInfo info = extract("");

        assertThat(info.getVmVersion()).isNull();
        assertThat(info.getVmVersionInfo()).isNull();
    }

    @Test
    void test_with_no_tags() throws Exception {
        ParserInfo info = extract("""
            <vm_version>
            </vm_version>
            """);

        assertThat(info.getVmVersion()).isNull();
        assertThat(info.getVmVersionInfo()).isNull();
    }

    @Test
    void test_with_empty_tags() throws Exception {
        ParserInfo info = extract("""
            <vm_version>
                <name></name>
                <release></release>
                <info></info>
            </vm_version>
            """);

        assertThat(info.getVmVersion()).isNull();
        assertThat(info.getVmVersionInfo()).isNull();
    }

    @Test
    void name_and_release_together_use_combined_format() throws Exception {
        ParserInfo info = extract("""
            <vm_version>
                <name>OpenJDK 64-Bit Server VM</name>
                <release>17.0.21</release>
                <info></info>
            </vm_version>
            """);

        assertThat(info.getVmVersion()).isEqualTo("OpenJDK 64-Bit Server VM (17.0.21)");
        assertThat(info.getVmVersionInfo()).isNull();
    }

    @Test
    void only_name_is_used_when_release_is_missing() throws Exception {
        ParserInfo info = extract("""
            <vm_version>
                <name>OpenJDK 64-Bit Server VM</name>
            </vm_version>
            """);

        assertThat(info.getVmVersion()).isEqualTo("OpenJDK 64-Bit Server VM");
        assertThat(info.getVmVersionInfo()).isNull();
    }

    @Test
    void only_release_is_used_when_name_is_missing() throws Exception {
        ParserInfo info = extract("""
            <vm_version>
                <release>17.0.21</release>
            </vm_version>
            """);

        assertThat(info.getVmVersion()).isEqualTo("17.0.21");
    }

    @Test
    void neither_name_nor_release_leaves_vm_version_null() throws Exception {
        ParserInfo info = extract("""
            <vm_version>
                <info>OpenJDK 64-Bit Server VM for windows-amd64 JRE</info>
            </vm_version>
            """);

        assertThat(info.getVmVersion()).isNull();
        assertThat(info.getVmVersionInfo()).isEqualTo("OpenJDK 64-Bit Server VM for windows-amd64 JRE");
    }

    @Test
    void existing_vm_version_is_preserved() throws Exception {
        Path logFile = Files.writeString(tempDir.resolve("hotspot.log"), """
            <?xml version='1.0' encoding='UTF-8'?>
            <hotspot_log version='160 1' process='1' time_ms='1791305269617'>
            <vm_version>
                <name>OpenJDK 64-Bit Server VM</name>
                <release>17.0.21</release>
            </vm_version>
            </hotspot_log>
            """);

        ParserInfo info = new ParserInfo();
        info.setVmVersion("already set");
        new HeaderInfoExtractor(logFile, new SessionMetadata("hotspot.log", JitLogFormat.HOTSPOT)).extract(info);

        assertThat(info.getVmVersion()).isEqualTo("already set");
    }

    @Test
    void existing_vm_version_info_is_preserved() throws Exception {
        Path logFile = Files.writeString(tempDir.resolve("hotspot.log"), """
            <?xml version='1.0' encoding='UTF-8'?>
            <hotspot_log version='160 1' process='1' time_ms='1791305269617'>
            <vm_version>
                <name>OpenJDK 64-Bit Server VM</name>
                <release>17.0.21</release>
                <info>OpenJDK 64-Bit Server VM for windows-amd64 JRE</info>
            </vm_version>
            </hotspot_log>
            """);

        ParserInfo info = new ParserInfo();
        info.setVmVersion("already set");
        info.setVmVersionInfo("already set info");
        new HeaderInfoExtractor(logFile, new SessionMetadata("hotspot.log", JitLogFormat.HOTSPOT)).extract(info);

        assertThat(info.getVmVersion()).isEqualTo("already set");
        assertThat(info.getVmVersionInfo()).isEqualTo("already set info");
    }

    @Test
    void existing_vm_version_info_is_preserved1() {
        ParserInfo info = new ParserInfo();
        info.setVmVersion("already set");
        info.setVmVersionInfo("already set info");
        new HeaderInfoExtractor(Path.of("te"), new SessionMetadata("hotspot.log", JitLogFormat.HOTSPOT)).extract(info);

        assertThat(info.getVmVersion()).isEqualTo("already set");
        assertThat(info.getVmVersionInfo()).isEqualTo("already set info");
        assertThat(info.getWarnings())
            .hasSize(1)
            .first()
            .asString()
            .containsIgnoringCase("Could not read JVM log header (hotspot.log): te");
    }
}

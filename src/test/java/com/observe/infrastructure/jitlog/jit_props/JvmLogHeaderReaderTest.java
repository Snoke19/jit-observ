package com.observe.infrastructure.jitlog.jit_props;

import com.observe.infrastructure.jitlog.jit_props.JvmLogHeaderReader.JvmLogHeader;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

class JvmLogHeaderReaderTest {

    @TempDir
    Path tempDir;

    @Test
    void vm_version_without_vm_arguments_yields_header_with_null_vm_arguments() throws Exception {
        Path log = writeLog("vm-version-only.log", """
            <?xml version='1.0' encoding='UTF-8'?>
            <hotspot_log version='160 1' process='1' time_ms='1791305269617'>
            <vm_version>
            <name>OpenJDK 64-Bit Server VM</name>
            <release>17.0.21.1+2-LTS</release>
            </vm_version>
            </hotspot_log>
            """);

        Optional<JvmLogHeader> header = JvmLogHeaderReader.readHeader(log);

        assertThat(header).isPresent();
        assertThat(header.get().vmVersion()).isNotNull();
        assertThat(header.get().vmVersion().release()).isEqualTo("17.0.21.1+2-LTS");
        assertThat(header.get().vmArguments()).isNull();
    }

    @Test
    void vm_arguments_without_vm_version_yields_header_with_null_vm_version() throws Exception {
        Path log = writeLog("vm-arguments-only.log", """
            <?xml version='1.0' encoding='UTF-8'?>
            <hotspot_log version='160 1' process='1' time_ms='1791305269617'>
            <vm_arguments>
            <args>-XX:+LogCompilation</args>
            <command>com.example.Main</command>
            <properties>
            java.class.path=/app/classes:/app/lib/a.jar
            </properties>
            </vm_arguments>
            </hotspot_log>
            """);

        Optional<JvmLogHeader> header = JvmLogHeaderReader.readHeader(log);

        assertThat(header).isPresent();
        assertThat(header.get().vmVersion()).isNull();
        assertThat(header.get().vmArguments()).isNotNull();
        assertThat(header.get().vmArguments().properties().raw().get("java.class.path"))
            .isEqualTo("/app/classes:/app/lib/a.jar");
    }

    @Test
    void log_without_header_blocks_yields_empty() throws Exception {
        Path log = writeLog("no-header.log", """
            <?xml version='1.0' encoding='UTF-8'?>
            <hotspot_log version='160 1' process='1' time_ms='1791305269617'>
            </hotspot_log>
            """);

        assertThat(JvmLogHeaderReader.readHeader(log)).isEmpty();
    }

    @Test
    void complete_header_yields_both_blocks() throws Exception {
        Path log = writeLog("complete.log", """
            <?xml version='1.0' encoding='UTF-8'?>
            <hotspot_log version='160 1' process='1' time_ms='1791305269617'>
            <vm_version>
            <name>OpenJDK 64-Bit Server VM</name>
            <release>17.0.21.1+2-LTS</release>
            </vm_version>
            <vm_arguments>
            <command>com.example.Main</command>
            <properties>
            java.class.path=/app/classes
            </properties>
            </vm_arguments>
            </hotspot_log>
            """);

        Optional<JvmLogHeader> header = JvmLogHeaderReader.readHeader(log);

        assertThat(header).isPresent();
        assertThat(header.get().vmVersion()).isNotNull();
        assertThat(header.get().vmArguments()).isNotNull();
        assertThat(header.get().vmArguments().command()).isEqualTo("com.example.Main");
    }

    private Path writeLog(String name, String content) throws Exception {
        return Files.writeString(tempDir.resolve(name), content);
    }
}

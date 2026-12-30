package com.observe.infrastructure.jitlog.extract.props;

import com.observe.infrastructure.jitlog.extract.props.JvmLogHeaderReader.JvmLogHeader;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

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

    @Test
    void vm_version_maps_name_release_and_info_to_their_own_distinct_fields() throws Exception {
        Path log = writeLog("vm-version-all-fields.log", """
            <?xml version='1.0' encoding='UTF-8'?>
            <hotspot_log version='160 1' process='1' time_ms='1791305269617'>
            <vm_version>
            <name>NAME_VALUE</name>
            <release>RELEASE_VALUE</release>
            <info>INFO_VALUE</info>
            </vm_version>
            </hotspot_log>
            """);

        Optional<JvmLogHeader> header = JvmLogHeaderReader.readHeader(log);

        assertThat(header).isPresent();
        assertThat(header.get().vmVersion().name()).isEqualTo("NAME_VALUE");
        assertThat(header.get().vmVersion().release()).isEqualTo("RELEASE_VALUE");
        assertThat(header.get().vmVersion().info()).isEqualTo("INFO_VALUE");
    }

    @Test
    void vm_arguments_maps_args_command_launcher_and_properties_to_their_own_distinct_fields() throws Exception {
        Path log = writeLog("vm-arguments-all-fields.log", """
            <?xml version='1.0' encoding='UTF-8'?>
            <hotspot_log version='160 1' process='1' time_ms='1791305269617'>
            <vm_arguments>
            <args>ARGS_VALUE</args>
            <command>COMMAND_VALUE</command>
            <launcher>LAUNCHER_VALUE</launcher>
            <properties>
            some.key=PROPERTIES_VALUE
            </properties>
            </vm_arguments>
            </hotspot_log>
            """);

        Optional<JvmLogHeader> header = JvmLogHeaderReader.readHeader(log);

        assertThat(header).isPresent();
        assertThat(header.get().vmArguments().args()).isEqualTo("ARGS_VALUE");
        assertThat(header.get().vmArguments().command()).isEqualTo("COMMAND_VALUE");
        assertThat(header.get().vmArguments().launcher()).isEqualTo("LAUNCHER_VALUE");
        assertThat(header.get().vmArguments().properties().raw().get("some.key")).isEqualTo("PROPERTIES_VALUE");
    }

    @Test
    void vm_arguments_without_a_properties_element_does_not_crash_header_parsing() throws Exception {
        Path log = writeLog("no-properties.log", """
            <?xml version='1.0' encoding='UTF-8'?>
            <hotspot_log version='160 1' process='1' time_ms='1791305269617'>
            <vm_arguments>
            <args>-XX:+LogCompilation</args>
            <command>com.example.Main</command>
            </vm_arguments>
            </hotspot_log>
            """);

        Optional<JvmLogHeader> header = JvmLogHeaderReader.readHeader(log);

        assertThat(header).isPresent();
        assertThat(header.get().vmArguments()).isNotNull();
        assertThat(header.get().vmArguments().command()).isEqualTo("com.example.Main");
    }

    @Test
    void vm_arguments_with_an_empty_properties_element_does_not_crash_header_parsing() throws Exception {
        Path log = writeLog("empty-properties.log", """
            <?xml version='1.0' encoding='UTF-8'?>
            <hotspot_log version='160 1' process='1' time_ms='1791305269617'>
            <vm_arguments>
            <args>-XX:+LogCompilation</args>
            <properties></properties>
            </vm_arguments>
            </hotspot_log>
            """);

        Optional<JvmLogHeader> header = JvmLogHeaderReader.readHeader(log);

        assertThat(header).isPresent();
        assertThat(header.get().vmArguments()).isNotNull();
    }

    @Test
    void vm_version_with_an_unrecognized_child_element_does_not_fail_the_whole_header_parse() throws Exception {
        Path log = writeLog("vm-version-unknown-child.log", """
            <?xml version='1.0' encoding='UTF-8'?>
            <hotspot_log version='160 1' process='1' time_ms='1791305269617'>
            <vm_version>
            <name>OpenJDK 64-Bit Server VM</name>
            <release>17.0.21.1+2-LTS</release>
            <vendor>Eclipse Adoptium</vendor>
            </vm_version>
            </hotspot_log>
            """);

        Optional<JvmLogHeader> header = JvmLogHeaderReader.readHeader(log);

        assertThat(header).isPresent();
        assertThat(header.get().vmVersion().release()).isEqualTo("17.0.21.1+2-LTS");
    }

    @Test
    void vm_arguments_with_an_unrecognized_child_element_does_not_fail_the_whole_header_parse() throws Exception {
        Path log = writeLog("vm-arguments-unknown-child.log", """
            <?xml version='1.0' encoding='UTF-8'?>
            <hotspot_log version='160 1' process='1' time_ms='1791305269617'>
            <vm_arguments>
            <command>com.example.Main</command>
            <environment>JAVA_HOME=/opt/jdk</environment>
            </vm_arguments>
            </hotspot_log>
            """);

        Optional<JvmLogHeader> header = JvmLogHeaderReader.readHeader(log);

        assertThat(header).isPresent();
        assertThat(header.get().vmArguments().command()).isEqualTo("com.example.Main");
    }

    @Test
    void reading_a_nonexistent_file_propagates_as_an_io_exception() {
        Path missing = tempDir.resolve("does-not-exist.log");

        assertThatThrownBy(() -> JvmLogHeaderReader.readHeader(missing))
            .isInstanceOf(IOException.class);
    }

    private Path writeLog(String name, String content) throws Exception {
        return Files.writeString(tempDir.resolve(name), content);
    }
}
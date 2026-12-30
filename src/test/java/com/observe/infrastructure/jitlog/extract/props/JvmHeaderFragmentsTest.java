package com.observe.infrastructure.jitlog.extract.props;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import javax.xml.stream.XMLStreamException;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

public class JvmHeaderFragmentsTest {

    @TempDir
    Path tempDir;

    private Path xmlFile(String content) throws IOException {
        Path file = tempDir.resolve("log.xml");
        Files.writeString(file, content);
        return file;
    }

    @Test
    void extracts_vm_version_and_vm_arguments_fragments_in_document_order() throws Exception {
        Path file = xmlFile("""
            <?xml version="1.0" encoding="UTF-8"?>
            <hotspot_log>
            <vm_version><name>OpenJDK</name><release>21.0.1</release></vm_version>
            <vm_arguments><args>-Xmx512m</args><command>Main</command></vm_arguments>
            <tty><task_queued/></tty>
            </hotspot_log>
            """);

        Map<String, String> fragments = JvmHeaderFragments.extractFragments(file);

        assertThat(fragments.keySet()).containsExactly("vm_version", "vm_arguments");
        assertThat(fragments.get("vm_version"))
            .contains("<name>OpenJDK</name>")
            .contains("<release>21.0.1</release>")
            .doesNotContain("args")
            .doesNotContain("task_queued");
        assertThat(fragments.get("vm_arguments"))
            .contains("<args>-Xmx512m</args>")
            .contains("<command>Main</command>")
            .doesNotContain("OpenJDK")
            .doesNotContain("task_queued");
    }

    @Test
    void ignores_unrelated_non_target_non_terminal_elements_while_continuing_to_scan() throws Exception {
        Path file = xmlFile("""
            <hotspot_log>
            <unrelated_header attr="x"/>
            <vm_version><name>OpenJDK</name></vm_version>
            <another_unrelated>content</another_unrelated>
            <vm_arguments><args>-Xmx1g</args></vm_arguments>
            </hotspot_log>
            """);

        Map<String, String> fragments = JvmHeaderFragments.extractFragments(file);

        assertThat(fragments.keySet()).containsExactly("vm_version", "vm_arguments");
        assertThat(fragments.get("vm_version")).contains("OpenJDK");
        assertThat(fragments.get("vm_arguments")).contains("-Xmx1g");
    }

    @Test
    void keeps_first_occurrence_when_a_target_element_appears_twice() throws Exception {
        Path file = xmlFile("""
            <hotspot_log>
            <vm_version><name>First</name></vm_version>
            <vm_version><name>Second</name></vm_version>
            <vm_arguments><args>-Xmx1g</args></vm_arguments>
            </hotspot_log>
            """);

        Map<String, String> fragments = JvmHeaderFragments.extractFragments(file);

        assertThat(fragments.keySet()).containsExactly("vm_version", "vm_arguments");
        assertThat(fragments.get("vm_version")).contains("First").doesNotContain("Second");
    }

    @Test
    void every_terminal_element_stops_scanning_before_further_targets_are_found() throws Exception {
        for (String terminal : List.of("tty", "compilation_log", "hotspot_log_done")) {
            Path file = xmlFile("""
                <hotspot_log>
                <vm_version><name>OpenJDK</name></vm_version>
                <%s><entry/></%s>
                <vm_arguments><args>-Xmx1g</args></vm_arguments>
                </hotspot_log>
                """.formatted(terminal, terminal));

            Map<String, String> fragments = JvmHeaderFragments.extractFragments(file);

            assertThat(fragments).containsOnlyKeys("vm_version");
        }
    }

    @Test
    void stops_immediately_when_a_terminal_element_appears_before_any_target() throws Exception {
        Path file = xmlFile("""
            <hotspot_log>
            <tty><task_queued/></tty>
            <vm_version><name>OpenJDK</name></vm_version>
            </hotspot_log>
            """);

        Map<String, String> fragments = JvmHeaderFragments.extractFragments(file);

        assertThat(fragments).isEmpty();
    }

    @Test
    void stops_scanning_once_both_targets_are_found_even_if_trailing_content_is_malformed() throws Exception {
        Path file = xmlFile(
            "<hotspot_log>\n"
                + "<vm_version><name>OpenJDK</name></vm_version>\n"
                + "<vm_arguments><args>-Xmx1g</args></vm_arguments>\n"
                + "<unterminated this is not valid xml < &garbage");

        Map<String, String> fragments = JvmHeaderFragments.extractFragments(file);

        assertThat(fragments.keySet()).containsExactly("vm_version", "vm_arguments");
    }

    @Test
    void nested_terminal_named_element_inside_a_captured_fragment_is_treated_as_ordinary_content() throws Exception {
        Path file = xmlFile("""
            <hotspot_log>
            <vm_version><name>OpenJDK</name></vm_version>
            <vm_arguments><args>before<tty>nested</tty>after</args></vm_arguments>
            </hotspot_log>
            """);

        Map<String, String> fragments = JvmHeaderFragments.extractFragments(file);

        assertThat(fragments.keySet()).containsExactly("vm_version", "vm_arguments");
        assertThat(fragments.get("vm_arguments")).contains("before").contains("nested").contains("after");
    }

    @Test
    void nested_target_named_element_inside_a_captured_fragment_is_treated_as_ordinary_content() throws Exception {
        Path file = xmlFile("""
            <hotspot_log>
            <vm_version><name>OpenJDK</name></vm_version>
            <vm_arguments>
            <args>outer</args>
            <vm_arguments><args>inner</args></vm_arguments>
            <command>Main</command>
            </vm_arguments>
            </hotspot_log>
            """);

        Map<String, String> fragments = JvmHeaderFragments.extractFragments(file);

        assertThat(fragments.keySet()).containsExactly("vm_version", "vm_arguments");
        assertThat(fragments.get("vm_arguments")).contains("outer").contains("inner").contains("<command>Main</command>");
    }

    @Test
    void preserves_attributes_on_the_captured_elements_root_tag() throws Exception {
        Path file = xmlFile("""
            <hotspot_log>
            <vm_version build="21+35"><name>OpenJDK</name></vm_version>
            <vm_arguments><args>-Xmx1g</args></vm_arguments>
            </hotspot_log>
            """);

        Map<String, String> fragments = JvmHeaderFragments.extractFragments(file);

        assertThat(fragments.get("vm_version")).contains("build=").contains("21+35");
    }

    @Test
    void returns_empty_map_when_document_contains_neither_target_nor_terminal_elements() throws Exception {
        Path file = xmlFile("""
            <hotspot_log>
            <unrelated>content</unrelated>
            </hotspot_log>
            """);

        Map<String, String> fragments = JvmHeaderFragments.extractFragments(file);

        assertThat(fragments).isEmpty();
    }

    @Test
    void returns_empty_map_for_an_empty_file() throws Exception {
        Path file = tempDir.resolve("empty.xml");
        Files.createFile(file);

        Map<String, String> fragments = JvmHeaderFragments.extractFragments(file);

        assertThat(fragments).isEmpty();
    }

    @Test
    void returns_empty_map_for_a_directory_path() throws Exception {
        Map<String, String> fragments = JvmHeaderFragments.extractFragments(tempDir);

        assertThat(fragments).isEmpty();
    }

    @Test
    void malformed_xml_surfaces_as_an_xml_stream_exception() throws Exception {
        Path file = xmlFile("<hotspot_log><vm_version><name>Oops</name></vm_version");

        assertThatThrownBy(() -> JvmHeaderFragments.extractFragments(file))
            .isInstanceOf(XMLStreamException.class);
    }

    @Test
    void document_with_a_doctype_declaration_is_rejected() throws Exception {
        Path file = xmlFile("""
            <?xml version="1.0"?>
            <!DOCTYPE hotspot_log [<!ENTITY xxe SYSTEM "file:///etc/passwd">]>
            <hotspot_log>
            <vm_version><name>&xxe;</name></vm_version>
            </hotspot_log>
            """);

        assertThatThrownBy(() -> JvmHeaderFragments.extractFragments(file))
            .isInstanceOf(XMLStreamException.class);
    }

    @Test
    void copying_a_target_element_on_a_stream_truncated_before_its_closing_tag_does_not_hang_or_corrupt_state() throws Exception {
        Path file = xmlFile("<vm_version><name>OpenJDK");

        assertThatThrownBy(() -> JvmHeaderFragments.extractFragments(file))
            .isInstanceOf(XMLStreamException.class);
    }

    @Test
    void copying_a_nested_target_element_truncated_partway_through_its_children_behaves_the_same_way() throws Exception {
        Path file = xmlFile("<hotspot_log><vm_version><name>OpenJDK</name></vm_version><vm_arguments><args>-Xmx1g");

        assertThatThrownBy(() -> JvmHeaderFragments.extractFragments(file))
            .isInstanceOf(XMLStreamException.class);
    }
}
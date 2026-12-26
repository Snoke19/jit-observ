package com.observe.domain.jitlog.extract;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import javax.xml.stream.XMLStreamException;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.stream.Collectors;

import static com.observe.domain.jitlog.extract.LogClasspathExtractor.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.AssertionsForClassTypes.assertThatThrownBy;

public class LogClasspathExtractorTest {

    @TempDir
    private static Path tempDir;

    @Test
    void test_log_file_not_exist() throws XMLStreamException, IOException {
        Path logPath = createLogFile("");
        Set<Path> paths = LogClasspathExtractor.readClassPaths(logPath, JAVA_CLASS_PATH, ";");

        assertThat(paths).isEmpty();
    }

    @Test
    void test_return_empty_set_for_non_existent_log_file() throws XMLStreamException, IOException {
        Path logPath = tempDir.resolve("missing.log");

        Set<Path> paths = LogClasspathExtractor.readClassPaths(logPath, JAVA_CLASS_PATH, ";");

        assertThat(paths).isEmpty();
    }

    @Test
    void test_parsing_properties_class_path_empty_value() throws IOException, XMLStreamException {
        Path logPath = createLogFile(createLogWithProperties(Map.of()));

        Set<Path> paths = LogClasspathExtractor.readClassPaths(logPath, JAVA_CLASS_PATH, ";");
        List<Path> pathList = new ArrayList<>(paths);

        assertThat(pathList).isEmpty();
    }

    @Test
    void test_parsing_properties_path() throws IOException, XMLStreamException {
        Path logPath = createLogFile(createLogWithProperties(Map.of(
            JAVA_CLASS_PATH, "target/classes;.;libs/dep.jar"
        )));

        Set<Path> paths = LogClasspathExtractor.readClassPaths(logPath, JAVA_CLASS_PATH, ";");
        List<Path> pathList = new ArrayList<>(paths);

        assertThat(pathList.size()).isEqualTo(3);
        assertThat(paths).containsExactly(
            Path.of("target/classes"),
            Path.of("."),
            Path.of("libs/dep.jar")
        );
    }

    @Test
    void test_directory_instead_of_file_returns_empty_set() throws IOException, XMLStreamException {
        Path dirPath = tempDir.resolve("notAFile");
        Files.createDirectory(dirPath);

        Set<Path> paths = LogClasspathExtractor.readClassPaths(dirPath, JAVA_CLASS_PATH, ";");

        assertThat(paths).isEmpty();
    }

    @Test
    void test_zero_byte_log_file_returns_empty_set() throws IOException, XMLStreamException {
        Path logPath = tempDir.resolve("empty.log");
        Files.createFile(logPath);

        Set<Path> paths = LogClasspathExtractor.readClassPaths(logPath, JAVA_CLASS_PATH, ";");

        assertThat(paths).isEmpty();
    }

    @Test
    void test_malformed_xml_throws_xml_stream_exception() throws IOException {
        Path logPath = createLogFile("<hotspot_log><vm_arguments><properties>");

        assertThatThrownBy(() ->
            LogClasspathExtractor.readClassPaths(logPath, JAVA_CLASS_PATH, ";"))
            .isInstanceOf(XMLStreamException.class);
    }

    @Test
    void test_no_properties_element_returns_empty_set() throws IOException, XMLStreamException {
        Path logPath = createLogFile("""
            <?xml version='1.0' encoding='UTF-8'?>
            <hotspot_log version='160 1' process='1' time_ms='1791305269617'>
                <vm_arguments>
                </vm_arguments>
            </hotspot_log>
            """);

        Set<Path> paths = LogClasspathExtractor.readClassPaths(logPath, JAVA_CLASS_PATH, ";");

        assertThat(paths).isEmpty();
    }

    @Test
    void test_prefix_not_at_start_of_line_is_ignored() throws IOException, XMLStreamException {
        // prefix appears but not as the start of a (trimmed) line, so it should not match
        Path logPath = createLogFile(createLogWithProperties(Map.of(
            "not." + JAVA_CLASS_PATH, "should/not/be/picked/up"
        )));

        Set<Path> paths = LogClasspathExtractor.readClassPaths(logPath, JAVA_CLASS_PATH, ";");

        assertThat(paths).isEmpty();
    }

    @Test
    void test_duplicate_entries_are_deduplicated() throws IOException, XMLStreamException {
        Path logPath = createLogFile(createLogWithProperties(Map.of(
            JAVA_CLASS_PATH, "libs/dep.jar;libs/dep.jar;target/classes"
        )));

        Set<Path> paths = LogClasspathExtractor.readClassPaths(logPath, JAVA_CLASS_PATH, ";");

        assertThat(paths).containsExactly(
            Path.of("libs/dep.jar"),
            Path.of("target/classes")
        );
    }

    @Test
    void test_blank_and_whitespace_only_entries_are_skipped() throws IOException, XMLStreamException {
        Path logPath = createLogFile(createLogWithProperties(Map.of(
            JAVA_CLASS_PATH, "target/classes;;   ;libs/dep.jar"
        )));

        Set<Path> paths = LogClasspathExtractor.readClassPaths(logPath, JAVA_CLASS_PATH, ";");

        assertThat(paths).containsExactly(
            Path.of("target/classes"),
            Path.of("libs/dep.jar")
        );
    }

    @Test
    void test_leading_and_trailing_whitespace_on_line_is_trimmed() throws IOException, XMLStreamException {
        String xml = """
            <?xml version='1.0' encoding='UTF-8'?>
            <hotspot_log version='160 1' process='1' time_ms='1791305269617'>
                <vm_arguments>
                    <properties>
                            %starget/classes;libs/dep.jar\s\s\s
                    </properties>
                </vm_arguments>
            </hotspot_log>
            """.formatted(JAVA_CLASS_PATH);
        Path logPath = createLogFile(xml);

        Set<Path> paths = LogClasspathExtractor.readClassPaths(logPath, JAVA_CLASS_PATH, ";");

        assertThat(paths).containsExactly(
            Path.of("target/classes"),
            Path.of("libs/dep.jar")
        );
    }

    @Test
    void test_different_separator_character() throws IOException, XMLStreamException {
        Path logPath = createLogFile(createLogWithProperties(Map.of(
            JAVA_CLASS_PATH, "target/classes:libs/dep.jar:."
        )));

        Set<Path> paths = LogClasspathExtractor.readClassPaths(logPath, JAVA_CLASS_PATH, ":");

        assertThat(paths).containsExactly(
            Path.of("target/classes"),
            Path.of("libs/dep.jar"),
            Path.of(".")
        );
    }

    @Test
    void test_separator_that_is_a_regex_special_character() throws IOException, XMLStreamException {
        Path logPath = createLogFile(createLogWithProperties(Map.of(
            JAVA_CLASS_PATH, "target/classes.libs/dep.jar"
        )));

        Set<Path> paths = LogClasspathExtractor.readClassPaths(logPath, JAVA_CLASS_PATH, ".");

        assertThat(paths).containsExactly(
            Path.of("target/classes"),
            Path.of("libs/dep"),
            Path.of("jar")
        );
    }

    @Test
    void test_only_matching_prefix_extracted_when_multiple_properties_present() throws IOException, XMLStreamException {
        Map<String, String> properties = new LinkedHashMap<>();
        properties.put(JAVA_HOME, "/usr/lib/jvm/jdk-21");
        properties.put(SUN_BOOT_LIBRARY_PATH, "/usr/lib/jvm/jdk-21/lib");
        properties.put(JAVA_LIBRARY_PATH, "/usr/lib/jvm/jdk-21/lib:/usr/lib");
        properties.put(JAVA_CLASS_PATH, "target/classes;libs/dep.jar");

        Path logPath = createLogFile(createLogWithProperties(properties));

        Set<Path> paths = LogClasspathExtractor.readClassPaths(logPath, JAVA_CLASS_PATH, ";");

        assertThat(paths).containsExactly(
            Path.of("target/classes"),
            Path.of("libs/dep.jar")
        );
    }

    @Test
    void test_extracting_java_home_property_instead_of_classpath() throws IOException, XMLStreamException {
        Map<String, String> properties = new LinkedHashMap<>();
        properties.put(JAVA_HOME, "/usr/lib/jvm/jdk-21");
        properties.put(JAVA_CLASS_PATH, "target/classes");

        Path logPath = createLogFile(createLogWithProperties(properties));

        Set<Path> paths = LogClasspathExtractor.readClassPaths(logPath, JAVA_HOME, ";");

        assertThat(paths).containsExactly(Path.of("/usr/lib/jvm/jdk-21"));
    }

    @Test
    void test_insertion_order_is_preserved_in_result() throws IOException, XMLStreamException {
        Path logPath = createLogFile(createLogWithProperties(Map.of(
            JAVA_CLASS_PATH, "z/last;a/first;m/middle"
        )));

        Set<Path> paths = LogClasspathExtractor.readClassPaths(logPath, JAVA_CLASS_PATH, ";");
        List<Path> pathList = new ArrayList<>(paths);

        assertThat(pathList).containsExactly(
            Path.of("z/last"),
            Path.of("a/first"),
            Path.of("m/middle")
        );
    }

    @Test
    void test_properties_outside_vm_arguments_are_still_captured() throws IOException, XMLStreamException {
        Path logPath = createLogFile("""
            <?xml version='1.0' encoding='UTF-8'?>
            <hotspot_log version='160 1' process='1' time_ms='1791305269617'>
                <properties>
                    %starget/classes
                </properties>
            </hotspot_log>
            """.formatted(JAVA_CLASS_PATH));

        Set<Path> paths = LogClasspathExtractor.readClassPaths(logPath, JAVA_CLASS_PATH, ";");

        assertThat(paths).containsExactly(Path.of("target/classes"));
    }

    @Test
    void test_properties_outside_vm_arguments_are_still_captured1111() throws IOException {
        Path logPath = createLogFile("""
            <?xml version='1.0' encoding='UTF-8'?>
            <hotspot_log version='160 1' process='1' time_ms='1791305269617'>
                <properties>
                    %starget/classes
            </hotspot_log>
            """.formatted(JAVA_CLASS_PATH));

        assertThatThrownBy(() -> LogClasspathExtractor.readClassPaths(logPath, JAVA_CLASS_PATH, ";"))
            .isInstanceOf(XMLStreamException.class);
    }

    @Test
    void test_auto_detects_colon_separated_classpath() throws IOException, XMLStreamException {
        Path logPath = createLogFile(createLogWithProperties(Map.of(
            JAVA_CLASS_PATH, "/a.jar:/b.jar"
        )));

        Set<Path> paths = LogClasspathExtractor.readClassPaths(logPath, JAVA_CLASS_PATH);

        assertThat(paths).containsExactly(
            Path.of("/a.jar"),
            Path.of("/b.jar")
        );
    }

    @Test
    void test_auto_detects_semicolon_separated_windows_classpath() throws IOException, XMLStreamException {
        Path logPath = createLogFile(createLogWithProperties(Map.of(
            JAVA_CLASS_PATH, "C:\\a.jar;D:\\b.jar"
        )));

        Set<Path> paths = LogClasspathExtractor.readClassPaths(logPath, JAVA_CLASS_PATH);

        assertThat(paths).containsExactly(
            Path.of("C:\\a.jar"),
            Path.of("D:\\b.jar")
        );
    }

    @Test
    void test_single_windows_drive_path_is_not_split() throws IOException, XMLStreamException {
        Path logPath = createLogFile(createLogWithProperties(Map.of(
            JAVA_CLASS_PATH, "C:\\app\\classes"
        )));

        Set<Path> paths = LogClasspathExtractor.readClassPaths(logPath, JAVA_CLASS_PATH);

        assertThat(paths).containsExactly(
            Path.of("C:\\app\\classes")
        );
    }

    @Test
    void test_windows_drive_colon_is_not_a_separator_in_a_colon_list() throws IOException, XMLStreamException {
        Path logPath = createLogFile(createLogWithProperties(Map.of(
            JAVA_CLASS_PATH, "/a:C:/b"
        )));

        Set<Path> paths = LogClasspathExtractor.readClassPaths(logPath, JAVA_CLASS_PATH);

        assertThat(paths).containsExactly(Path.of("/a"), Path.of("C:/b"));
    }

    @Test
    void test_read_property_returns_java_home_as_a_single_value() throws IOException, XMLStreamException {
        Map<String, String> properties = new LinkedHashMap<>();
        properties.put(JAVA_HOME, "C:\\Program Files\\Java\\jdk-21");
        properties.put(JAVA_CLASS_PATH, "target/classes;libs/dep.jar");

        Path logPath = createLogFile(createLogWithProperties(properties));

        assertThat(LogClasspathExtractor.readProperty(logPath, JAVA_HOME))
            .contains("C:\\Program Files\\Java\\jdk-21");
    }

    @Test
    void test_wildcard_entry_is_kept_as_raw_entry_and_skipped_as_path() throws IOException, XMLStreamException {
        Path logPath = createLogFile(createLogWithProperties(Map.of(
            JAVA_CLASS_PATH, "target/classes;libs/*"
        )));

        assertThat(LogClasspathExtractor.readClassPathEntries(logPath, JAVA_CLASS_PATH))
            .containsExactly("target/classes", "libs/*");
        assertThat(LogClasspathExtractor.readClassPaths(logPath, JAVA_CLASS_PATH))
            .containsExactly(Path.of("target/classes"));
    }

    @Test
    void test_content_after_properties_closing_tag_is_ignored() throws IOException, XMLStreamException {
        Path logPath = createLogFile("""
            <?xml version='1.0' encoding='UTF-8'?>
            <hotspot_log version='160 1' process='1' time_ms='1791305269617'>
                <vm_arguments>
                    <properties>
                        %starget/classes
                    </properties>
                </vm_arguments>
                <other>
                    %slibs/should-not-appear.jar
                </other>
            </hotspot_log>
            """.formatted(JAVA_CLASS_PATH, JAVA_CLASS_PATH));

        Set<Path> paths = LogClasspathExtractor.readClassPaths(logPath, JAVA_CLASS_PATH, ";");

        assertThat(paths).containsExactly(Path.of("target/classes"));
    }

    @Test
    void test_stops_reading_after_properties_even_if_rest_of_file_is_malformed() throws IOException, XMLStreamException {
        Path logPath = createLogFile("""
            <?xml version='1.0' encoding='UTF-8'?>
            <hotspot_log version='160 1' process='1' time_ms='1791305269617'>
                <vm_arguments>
                    <properties>
                        %starget/classes
                    </properties>
                </vm_arguments>
                <this is not valid xml at all <<<
            """.formatted(JAVA_CLASS_PATH));

        Set<Path> paths = LogClasspathExtractor.readClassPaths(logPath, JAVA_CLASS_PATH, ";");

        assertThat(paths).containsExactly(Path.of("target/classes"));
    }

    private Path createLogFile(String content) throws IOException {
        Path logPath = tempDir.resolve("hotspot.log");
        Files.writeString(logPath, content);
        return logPath;
    }

    private String createLogWithProperties(Map<String, String> properties) {
        String propertiesXml = properties.entrySet().stream()
            .map(entry -> "    " + entry.getKey() + entry.getValue())
            .collect(Collectors.joining("\n"));

        return """
            <?xml version='1.0' encoding='UTF-8'?>
            <hotspot_log version='160 1' process='1' time_ms='1791305269617'>
                <vm_arguments>
                    <properties>
            %s
                    </properties>
                </vm_arguments>
            </hotspot_log>
            """.formatted(propertiesXml);
    }
}

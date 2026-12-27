package com.observe.domain.jitlog.parser;

import com.observe.domain.jitlog.parser.classpath.ClassLocationConfigurer;
import com.observe.exception.SessionParseException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.junit.jupiter.MockitoExtension;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.stream.Collectors;

import static com.observe.domain.jitlog.extract.LogClasspathExtractor.JAVA_CLASS_PATH;
import static com.observe.domain.jitlog.extract.LogClasspathExtractor.LAMBDA_DUMP_PROXY_CLASSES;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@ExtendWith(MockitoExtension.class)
class ClassLocationConfigurerTest {

    @TempDir
    Path tempDir;

    @Test
    void configures_absolute_classpath_and_lambda_dump_without_sources() throws Exception {
        Path classes = Files.createDirectory(tempDir.resolve("classes"));
        Path jar = Files.writeString(tempDir.resolve("dep.jar"), "dep");
        Path dump = Files.createDirectory(tempDir.resolve("dump"));
        Path log = logFile(Map.of(JAVA_CLASS_PATH, classes + ";" + jar, LAMBDA_DUMP_PROXY_CLASSES, dump.toString()));

        var result = ClassLocationConfigurer.configure(log, "test");

        assertThat(result.classLocations()).containsExactly(classes.toString(), jar.toString(), dump.toString());
        assertThat(result.warnings()).isEmpty();
    }

    @Test
    void skips_relative_paths_even_if_they_exist_on_the_server() throws Exception {
        Path log = logFile(Map.of(JAVA_CLASS_PATH, "target/classes",
            LAMBDA_DUMP_PROXY_CLASSES, "dump"));

        var result = ClassLocationConfigurer.configure(log, "test");

        assertThat(result.classLocations()).isEmpty();
        assertThat(result.warnings()).anyMatch(w -> w.contains("relative classpath"))
            .anyMatch(w -> w.contains("relative lambda proxy"))
            .anyMatch(w -> w.contains("No class locations"));
    }

    @Test
    void skips_missing_wildcard_and_invalid_locations() throws Exception {
        Path missing = tempDir.resolve("missing.jar");
        Path file = Files.writeString(tempDir.resolve("not-a-dir"), "file");
        Path log = logFile(Map.of(JAVA_CLASS_PATH, missing + ";libs/*",
            LAMBDA_DUMP_PROXY_CLASSES, file.toString()));

        var result = ClassLocationConfigurer.configure(log, "test");

        assertThat(result.classLocations()).isEmpty();
        assertThat(result.warnings()).anyMatch(w -> w.contains("not a readable directory or file"))
            .anyMatch(w -> w.contains("wildcard"))
            .anyMatch(w -> w.contains("not a readable directory"));
    }

    @Test
    void rejects_malformed_property_xml() throws IOException {
        Path log = Files.writeString(tempDir.resolve("invalid.log"), "<hotspot_log><properties>broken");
        assertThatThrownBy(() -> ClassLocationConfigurer.configure(log, "test"))
            .isInstanceOfSatisfying(SessionParseException.class, failure ->
                assertThat(failure.kind()).isEqualTo(SessionParseException.Kind.PARSE_FAILURE));
    }

    @Test
    void warns_when_classpath_is_missing() throws Exception {
        var result = ClassLocationConfigurer.configure(logFile(Map.of()), "test");
        assertThat(result.classLocations()).isEmpty();
        assertThat(result.warnings()).singleElement().asString().contains("No class locations", "test");
    }

    private Path logFile(Map<String, String> properties) throws IOException {
        String lines = properties.entrySet().stream()
            .map(entry -> entry.getKey() + entry.getValue()).collect(Collectors.joining("\n"));
        Path log = tempDir.resolve("hotspot.log");
        return Files.writeString(log, """
            <?xml version="1.0"?>
            <hotspot_log><vm_arguments><properties>
            %s
            </properties></vm_arguments></hotspot_log>
            """.formatted(lines));
    }
}

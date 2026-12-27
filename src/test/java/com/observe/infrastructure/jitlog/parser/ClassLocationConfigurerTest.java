package com.observe.infrastructure.jitlog.parser;

import com.observe.exception.SessionParseException;
import com.observe.infrastructure.jitlog.parser.classpath.ClassLocationConfigurer;
import com.observe.infrastructure.jitlog.parser.classpath.ClassLocations;
import com.observe.infrastructure.jitlog.parser.classpath.ClassPathResolver;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.junit.jupiter.MockitoExtension;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@ExtendWith(MockitoExtension.class)
class ClassLocationConfigurerTest {

    @TempDir
    Path tempDir;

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

    @Test
    void vm_version_without_vm_arguments_is_treated_as_missing_properties() throws Exception {
        Path log = Files.writeString(tempDir.resolve("vm-version-only.log"), """
            <?xml version='1.0' encoding='UTF-8'?>
            <hotspot_log version='160 1' process='1' time_ms='1791305269617'>
            <vm_version>
            <name>OpenJDK 64-Bit Server VM</name>
            </vm_version>
            </hotspot_log>
            """);

        var result = ClassLocationConfigurer.configure(log, "test");

        assertThat(result.classLocations()).isEmpty();
        assertThat(result.warnings()).singleElement().asString().contains("No class locations", "test");
    }

    @Test
    void log_without_header_blocks_is_treated_as_missing_properties() throws Exception {
        Path log = Files.writeString(tempDir.resolve("no-header.log"), """
            <?xml version='1.0' encoding='UTF-8'?>
            <hotspot_log version='160 1' process='1' time_ms='1791305269617'>
            </hotspot_log>
            """);

        var result = ClassLocationConfigurer.configure(log, "test");

        assertThat(result.classLocations()).isEmpty();
        assertThat(result.warnings()).singleElement().asString().contains("No class locations", "test");
    }

    @Test
    void complete_header_resolves_classpath_from_properties() throws Exception {
        Path log = Files.writeString(tempDir.resolve("complete.log"), """
            <?xml version='1.0' encoding='UTF-8'?>
            <hotspot_log version='160 1' process='1' time_ms='1791305269617'>
            <vm_version>
            <name>OpenJDK 64-Bit Server VM</name>
            <release>17.0.21.1+2-LTS</release>
            </vm_version>
            <vm_arguments>
            <properties>
            java.class.path=%s
            </properties>
            </vm_arguments>
            </hotspot_log>
            """.formatted(tempDir));

        var result = ClassLocationConfigurer.configure(log, "test");

        assertThat(result.classLocations()).containsExactly(tempDir.toString());
        assertThat(result.warnings()).isEmpty();
    }

    @Test
    void resolved_locations_defensively_copy_inputs_preserve_order_and_are_unmodifiable() {
        Set<String> locations = new LinkedHashSet<>(List.of("/second", "/first"));
        List<String> warnings = new ArrayList<>(List.of("first warning", "second warning"));

        var resolved = new ClassLocations(locations, warnings);
        locations.add("/later");
        warnings.add("later warning");

        assertThat(resolved.classLocations()).containsExactly("/second", "/first");
        assertThat(resolved.warnings()).containsExactly("first warning", "second warning");
        assertThatThrownBy(() -> resolved.classLocations().add("/other"))
            .isInstanceOf(UnsupportedOperationException.class);
        assertThatThrownBy(() -> resolved.warnings().add("other"))
            .isInstanceOf(UnsupportedOperationException.class);
    }

    @Test
    void resolved_classpath_defensively_copies_inputs_preserve_order_and_are_unmodifiable() {
        Set<String> locations = new LinkedHashSet<>(List.of("z/last", "a/first"));
        List<String> warnings = new ArrayList<>(List.of("first warning", "second warning"));

        var resolved = new ClassPathResolver.Resolved(locations, warnings);
        locations.add("m/later");
        warnings.add("later warning");

        assertThat(resolved.locations()).containsExactly("z/last", "a/first");
        assertThat(resolved.warnings()).containsExactly("first warning", "second warning");
        assertThatThrownBy(() -> resolved.locations().add("other"))
            .isInstanceOf(UnsupportedOperationException.class);
        assertThatThrownBy(() -> resolved.warnings().add("other"))
            .isInstanceOf(UnsupportedOperationException.class);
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

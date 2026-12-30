package com.observe.infrastructure.jitlog.parser.classpath;

import com.observe.exception.SessionParseException;
import com.observe.infrastructure.jitlog.jit_props.classpath.ClassLocationConfigurer;
import com.observe.infrastructure.jitlog.jit_props.classpath.ClassLocations;
import com.observe.infrastructure.jitlog.jit_props.classpath.ClassPathResolver;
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
        ClassLocations result = ClassLocationConfigurer.configure(logFile(Map.of()), "test");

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

        ClassLocations result = ClassLocationConfigurer.configure(log, "test");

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

        ClassLocations result = ClassLocationConfigurer.configure(log, "test");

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

        ClassLocations result = ClassLocationConfigurer.configure(log, "test");

        assertThat(result.classLocations()).containsExactly(tempDir.toString());
        assertThat(result.warnings()).isEmpty();
    }

    @Test
    void resolved_locations_defensively_copy_inputs_preserve_order_and_are_unmodifiable() {
        Set<String> locations = new LinkedHashSet<>(List.of("/second", "/first"));
        List<String> warnings = new ArrayList<>(List.of("first warning", "second warning"));

        ClassLocations resolved = new ClassLocations(locations, warnings);
        locations.add("/later");
        warnings.add("later warning");

        assertThat(resolved.classLocations()).containsExactly("/second", "/first");
        assertThat(resolved.warnings()).containsExactly("first warning", "second warning");
        assertThatThrownBy(() -> resolved.classLocations().add("/other")).isInstanceOf(UnsupportedOperationException.class);
        assertThatThrownBy(() -> resolved.warnings().add("other")).isInstanceOf(UnsupportedOperationException.class);
    }

    @Test
    void resolved_classpath_defensively_copies_inputs_preserve_order_and_are_unmodifiable() {
        Set<String> locations = new LinkedHashSet<>(List.of("z/last", "a/first"));
        List<String> warnings = new ArrayList<>(List.of("first warning", "second warning"));

        ClassPathResolver.Resolved resolved = new ClassPathResolver.Resolved(locations, warnings);
        locations.add("m/later");
        warnings.add("later warning");

        assertThat(resolved.locations()).containsExactly("z/last", "a/first");
        assertThat(resolved.warnings()).containsExactly("first warning", "second warning");
        assertThatThrownBy(() -> resolved.locations().add("other")).isInstanceOf(UnsupportedOperationException.class);
        assertThatThrownBy(() -> resolved.warnings().add("other")).isInstanceOf(UnsupportedOperationException.class);
    }

    @Test
    void rejects_a_null_log_file() {
        assertThatThrownBy(() -> ClassLocationConfigurer.configure(null, "test"))
            .isInstanceOf(NullPointerException.class)
            .hasMessage("logFile");
    }

    @Test
    void rejects_a_null_log_display_name() throws IOException {
        Path log = Files.writeString(tempDir.resolve("log.log"), "<hotspot_log></hotspot_log>");

        assertThatThrownBy(() -> ClassLocationConfigurer.configure(log, null))
            .isInstanceOf(NullPointerException.class)
            .hasMessage("logDisplayName");
    }

    @Test
    void wraps_a_missing_log_file_as_a_storage_error() {
        Path missingLog = tempDir.resolve("does-not-exist.log");

        assertThatThrownBy(() -> ClassLocationConfigurer.configure(missingLog, "test"))
            .isInstanceOfSatisfying(SessionParseException.class, failure ->
                assertThat(failure.kind()).isEqualTo(SessionParseException.Kind.STORAGE_ERROR));
    }

    @Test
    void lambda_dump_directory_is_added_as_a_class_location_even_though_the_classpath_warning_still_fires() throws Exception {
        Path dumpDir = Files.createDirectory(tempDir.resolve("lambda-dump"));
        Path log = Files.writeString(tempDir.resolve("lambda-only.log"), """
            <?xml version='1.0' encoding='UTF-8'?>
            <hotspot_log version='160 1' process='1' time_ms='1791305269617'>
            <vm_version>
            <name>OpenJDK 64-Bit Server VM</name>
            </vm_version>
            <vm_arguments>
            <properties>
            jdk.internal.lambda.dumpProxyClasses=%s
            </properties>
            </vm_arguments>
            </hotspot_log>
            """.formatted(dumpDir));

        ClassLocations result = ClassLocationConfigurer.configure(log, "test");

        assertThat(result.classLocations()).containsExactly(dumpDir.toString());
        assertThat(result.warnings()).singleElement().asString().contains("No class locations were found in the JVM log", "test");
    }

    @Test
    void combines_classpath_entries_and_lambda_dump_directory_with_classpath_first() throws Exception {
        Path classesDir = Files.createDirectory(tempDir.resolve("classes"));
        Path dumpDir = Files.createDirectory(tempDir.resolve("lambda-dump"));
        Path log = Files.writeString(tempDir.resolve("combined.log"), """
            <?xml version='1.0' encoding='UTF-8'?>
            <hotspot_log version='160 1' process='1' time_ms='1791305269617'>
            <vm_version>
            <name>OpenJDK 64-Bit Server VM</name>
            </vm_version>
            <vm_arguments>
            <properties>
            java.class.path=%s
            jdk.internal.lambda.dumpProxyClasses=%s
            </properties>
            </vm_arguments>
            </hotspot_log>
            """.formatted(classesDir, dumpDir));

        ClassLocations result = ClassLocationConfigurer.configure(log, "test");

        assertThat(result.classLocations()).containsExactly(classesDir.toString(), dumpDir.toString());
        assertThat(result.warnings()).isEmpty();
    }

    @Test
    void does_not_duplicate_a_location_the_classpath_already_contributed() throws Exception {
        Path sharedDir = Files.createDirectory(tempDir.resolve("shared"));
        Path log = Files.writeString(tempDir.resolve("shared-dir.log"), """
            <?xml version='1.0' encoding='UTF-8'?>
            <hotspot_log version='160 1' process='1' time_ms='1791305269617'>
            <vm_version>
            <name>OpenJDK 64-Bit Server VM</name>
            </vm_version>
            <vm_arguments>
            <properties>
            java.class.path=%s
            jdk.internal.lambda.dumpProxyClasses=%s
            </properties>
            </vm_arguments>
            </hotspot_log>
            """.formatted(sharedDir, sharedDir));

        ClassLocations result = ClassLocationConfigurer.configure(log, "test");

        assertThat(result.classLocations()).containsExactly(sharedDir.toString());
        assertThat(result.warnings()).isEmpty();
    }

    @Test
    void warns_and_omits_the_lambda_dump_directory_when_it_is_relative() throws Exception {
        Path classesDir = Files.createDirectory(tempDir.resolve("classes"));
        Path log = Files.writeString(tempDir.resolve("relative-dump.log"), """
            <?xml version='1.0' encoding='UTF-8'?>
            <hotspot_log version='160 1' process='1' time_ms='1791305269617'>
            <vm_version>
            <name>OpenJDK 64-Bit Server VM</name>
            </vm_version>
            <vm_arguments>
            <properties>
            java.class.path=%s
            jdk.internal.lambda.dumpProxyClasses=relative/dump
            </properties>
            </vm_arguments>
            </hotspot_log>
            """.formatted(classesDir));

        ClassLocations result = ClassLocationConfigurer.configure(log, "test");

        assertThat(result.classLocations()).containsExactly(classesDir.toString());
        assertThat(result.warnings()).singleElement().asString()
            .contains("Skipped relative lambda proxy dump directory", "relative/dump");
    }

    @Test
    void warns_and_omits_the_lambda_dump_directory_when_it_does_not_exist_on_disk() throws Exception {
        Path classesDir = Files.createDirectory(tempDir.resolve("classes"));
        String missingDump = tempDir.resolve("missing-dump").toString();
        Path log = Files.writeString(tempDir.resolve("missing-dump.log"), """
            <?xml version='1.0' encoding='UTF-8'?>
            <hotspot_log version='160 1' process='1' time_ms='1791305269617'>
            <vm_version>
            <name>OpenJDK 64-Bit Server VM</name>
            </vm_version>
            <vm_arguments>
            <properties>
            java.class.path=%s
            jdk.internal.lambda.dumpProxyClasses=%s
            </properties>
            </vm_arguments>
            </hotspot_log>
            """.formatted(classesDir, missingDump));

        ClassLocations result = ClassLocationConfigurer.configure(log, "test");

        assertThat(result.classLocations()).containsExactly(classesDir.toString());
        assertThat(result.warnings()).singleElement().asString()
            .contains("not a readable directory", ".../missing-dump")
            .doesNotContain(missingDump);
    }

    @Test
    void combines_classpath_and_lambda_dump_warnings_in_processing_order() throws Exception {
        Path log = Files.writeString(tempDir.resolve("warnings.log"), """
            <?xml version='1.0' encoding='UTF-8'?>
            <hotspot_log version='160 1' process='1' time_ms='1791305269617'>
            <vm_version>
            <name>OpenJDK 64-Bit Server VM</name>
            </vm_version>
            <vm_arguments>
            <properties>
            java.class.path=%s/*
            jdk.internal.lambda.dumpProxyClasses=relative/dump
            </properties>
            </vm_arguments>
            </hotspot_log>
            """.formatted(tempDir));

        ClassLocations result = ClassLocationConfigurer.configure(log, "test");

        assertThat(result.classLocations()).isEmpty();
        assertThat(result.warnings()).hasSize(3);
        assertThat(result.warnings().get(0)).contains("Skipped wildcard classpath entry");
        assertThat(result.warnings().get(1)).contains("No class locations were found in the JVM log");
        assertThat(result.warnings().get(2)).contains("Skipped relative lambda proxy dump directory");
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

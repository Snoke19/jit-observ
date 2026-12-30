package com.observe.infrastructure.jitlog.extract.props.classpath;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

class LambdaDumpResolverTest {

    @TempDir
    Path tempDir;

    @Test
    void resolves_an_existing_directory() {
        List<String> warnings = new ArrayList<>();

        Optional<String> result = LambdaDumpResolver.resolve(tempDir.toString(), warnings);

        assertThat(result).contains(tempDir.toString());
        assertThat(warnings).isEmpty();
    }

    @Test
    void normalizes_the_resolved_directory() throws IOException {
        Path nested = Files.createDirectory(tempDir.resolve("dump"));
        List<String> warnings = new ArrayList<>();

        Optional<String> result = LambdaDumpResolver.resolve(tempDir + "/dump/../dump", warnings);

        assertThat(result).contains(nested.toString());
        assertThat(warnings).isEmpty();
    }

    @Test
    void skips_a_relative_directory_and_warns() {
        List<String> warnings = new ArrayList<>();

        Optional<String> result = LambdaDumpResolver.resolve("relative/dump", warnings);

        assertThat(result).isEmpty();
        assertThat(warnings).singleElement().asString()
            .contains("Skipped relative lambda proxy dump directory", "relative/dump");
    }

    @Test
    void skips_a_path_that_is_not_a_readable_directory_and_warns() {
        String missing = tempDir.resolve("does-not-exist").toString();
        List<String> warnings = new ArrayList<>();

        Optional<String> result = LambdaDumpResolver.resolve(missing, warnings);

        assertThat(result).isEmpty();
        assertThat(warnings).singleElement().asString()
            .contains("not a readable directory", ".../does-not-exist")
            .doesNotContain(missing);
    }

    @Test
    void skips_a_path_that_is_a_file_rather_than_a_directory_and_warns() throws IOException {
        Path file = Files.createFile(tempDir.resolve("dump.txt"));
        List<String> warnings = new ArrayList<>();

        Optional<String> result = LambdaDumpResolver.resolve(file.toString(), warnings);

        assertThat(result).isEmpty();
        assertThat(warnings).singleElement().asString().contains("not a readable directory");
    }

    @Test
    void skips_an_invalid_path_and_warns() {
        String invalid = "\u0000invalid";
        List<String> warnings = new ArrayList<>();

        Optional<String> result = LambdaDumpResolver.resolve(invalid, warnings);

        assertThat(result).isEmpty();
        assertThat(warnings).singleElement().asString()
            .contains("Skipped invalid lambda proxy dump directory", invalid);
    }

    @Test
    void appends_to_existing_warnings_rather_than_replacing_them() {
        List<String> warnings = new ArrayList<>(List.of("earlier warning"));

        LambdaDumpResolver.resolve("relative/dump", warnings);

        assertThat(warnings).hasSize(2);
        assertThat(warnings.get(0)).isEqualTo("earlier warning");
    }

    @Test
    void windows_absolute_dump_paths_are_not_reported_as_relative() {
        List<String> warnings = new ArrayList<>();

        Optional<String> result = LambdaDumpResolver.resolve("C:\\definitely-missing-9f3b2a\\dump", warnings);

        assertThat(result).isEmpty();
        assertThat(warnings).singleElement().asString()
            .contains("not a readable directory")
            .doesNotContain("Skipped relative");
    }

    @Test
    @EnabledOnOs(OS.WINDOWS)
    @DisplayName("Windows: invalid path characters trigger the InvalidPathException catch")
    void windows_invalid_path_characters_trigger_catch() {
        String invalid = "C:\\bad<char\\dump";
        List<String> warnings = new ArrayList<>();

        Optional<String> result = LambdaDumpResolver.resolve(invalid, warnings);

        assertThat(result).isEmpty();
        assertThat(warnings).singleElement().asString()
            .contains("Skipped invalid lambda proxy dump directory");
    }
}
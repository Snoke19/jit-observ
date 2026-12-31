package com.observe.infrastructure.jitlog.extract.props.classpath;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.*;
import java.util.function.Function;

import static org.assertj.core.api.Assertions.assertThat;

class ClassPathResolverTest {

    @TempDir
    Path tempDir;

    @Test
    void resolves_an_existing_directory_entry() {
        ClassPathResolver.Resolved result = ClassPathResolver.resolve(Set.of(tempDir.toString()), "test");

        assertThat(result.locations()).containsExactly(tempDir.toString());
        assertThat(result.warnings()).isEmpty();
    }

    @Test
    void resolves_an_existing_file_entry() throws IOException {
        Path jar = Files.createFile(tempDir.resolve("lib.jar"));

        ClassPathResolver.Resolved result = ClassPathResolver.resolve(Set.of(jar.toString()), "test");

        assertThat(result.locations()).containsExactly(jar.toString());
        assertThat(result.warnings()).isEmpty();
    }

    @Test
    void normalizes_resolved_paths() throws IOException {
        Path nested = Files.createDirectory(tempDir.resolve("nested"));
        String unnormalized = tempDir + "/nested/../nested";

        ClassPathResolver.Resolved result = ClassPathResolver.resolve(Set.of(unnormalized), "test");

        assertThat(result.locations()).containsExactly(nested.toString());
        assertThat(result.warnings()).isEmpty();
    }

    @Test
    void skips_wildcard_entries_and_warns() {
        String wildcardEntry = tempDir + "/*";

        ClassPathResolver.Resolved result = ClassPathResolver.resolve(Set.of(wildcardEntry), "test");

        assertThat(result.locations()).isEmpty();
        assertThat(result.warnings()).hasSize(2);
        assertThat(result.warnings()).anySatisfy(warning ->
            assertThat(warning).contains("Skipped wildcard classpath entry", ".../*")
                .doesNotContain(wildcardEntry));
    }

    @Test
    void skips_entries_with_question_mark_wildcard_and_warns() {
        String wildcardEntry = tempDir + "/lib?.jar";

        ClassPathResolver.Resolved result = ClassPathResolver.resolve(Set.of(wildcardEntry), "test");

        assertThat(result.locations()).isEmpty();
        assertThat(result.warnings()).hasSize(2);
        assertThat(result.warnings()).anySatisfy(warning ->
            assertThat(warning).contains("Skipped wildcard classpath entry"));
    }

    @Test
    void skips_relative_entries_and_warns() {
        ClassPathResolver.Resolved result = ClassPathResolver.resolve(Set.of("relative/path.jar"), "test");

        assertThat(result.locations()).isEmpty();
        assertThat(result.warnings()).hasSize(2);
        assertThat(result.warnings()).anySatisfy(warning ->
            assertThat(warning).contains("Skipped relative classpath entry", "relative/path.jar"));
    }

    @Test
    void skips_entries_that_do_not_exist_on_disk_and_warns() {
        String missing = tempDir.resolve("does-not-exist.jar").toString();

        ClassPathResolver.Resolved result = ClassPathResolver.resolve(Set.of(missing), "test");

        assertThat(result.locations()).isEmpty();
        assertThat(result.warnings()).hasSize(2);
        assertThat(result.warnings()).anySatisfy(warning ->
            assertThat(warning).contains("not a readable directory or file", ".../does-not-exist.jar")
                .doesNotContain(missing));
    }

    @Test
    void skips_invalid_paths_and_warns() {
        String invalid = "\u0000invalid";

        ClassPathResolver.Resolved result = ClassPathResolver.resolve(Set.of(invalid), "test");

        assertThat(result.locations()).isEmpty();
        assertThat(result.warnings()).hasSize(2);
        assertThat(result.warnings()).anySatisfy(warning ->
            assertThat(warning).contains("Skipped invalid classpath entry", invalid));
    }

    @Test
    void warns_when_no_entries_resolve_to_a_location() {
        ClassPathResolver.Resolved result = ClassPathResolver.resolve(Set.of(), "my-log.jfr");

        assertThat(result.locations()).isEmpty();
        assertThat(result.warnings()).singleElement().asString()
            .contains("No class locations were found in the JVM log", "my-log.jfr");
    }

    @Test
    void collects_warnings_for_every_bad_entry_while_still_resolving_good_ones() throws IOException {
        Path valid = Files.createDirectory(tempDir.resolve("classes"));
        Set<String> entries = new LinkedHashSet<>();
        entries.add(valid.toString());
        entries.add("relative.jar");
        entries.add(tempDir + "/*");

        ClassPathResolver.Resolved result = ClassPathResolver.resolve(entries, "test");

        assertThat(result.locations()).containsExactly(valid.toString());
        assertThat(result.warnings()).hasSize(2);
    }

    @Test
    void deduplicates_entries_that_resolve_to_the_same_normalized_path() throws IOException {
        Path dir = Files.createDirectory(tempDir.resolve("classes"));
        Set<String> entries = new LinkedHashSet<>();
        entries.add(dir.toString());
        entries.add(dir + "/.");

        ClassPathResolver.Resolved result = ClassPathResolver.resolve(entries, "test");

        assertThat(result.locations()).containsExactly(dir.toString());
        assertThat(result.warnings()).isEmpty();
    }

    @Test
    void preserves_insertion_order_of_resolved_locations() throws IOException {
        Path first = Files.createDirectory(tempDir.resolve("a-first"));
        Path second = Files.createDirectory(tempDir.resolve("z-second"));
        Set<String> entries = new LinkedHashSet<>();
        entries.add(second.toString());
        entries.add(first.toString());

        ClassPathResolver.Resolved result = ClassPathResolver.resolve(entries, "test");

        assertThat(result.locations()).containsExactly(second.toString(), first.toString());
    }

    @Test
    void windows_absolute_entries_are_not_reported_as_relative() {
        ClassPathResolver.Resolved result = ClassPathResolver.resolve(Set.of("C:\\definitely-missing-9f3b2a\\classes"), "test");

        assertThat(result.locations()).isEmpty();
        assertThat(result.warnings()).anySatisfy(warning -> assertThat(warning).contains("not a readable directory or file"));
        assertThat(result.warnings()).noneSatisfy(warning -> assertThat(warning).contains("Skipped relative classpath entry"));
    }

    @Test
    @EnabledOnOs(OS.WINDOWS)
    @DisplayName("Windows: path with invalid characters triggers the InvalidPathException catch")
    void windows_invalid_path_characters_trigger_catch() {
        String invalid = "C:\\bad<char\\lib.jar";

        ClassPathResolver.Resolved result = ClassPathResolver.resolve(Set.of(invalid), "test");

        assertThat(result.locations()).isEmpty();
        assertThat(result.warnings()).hasSize(2);
        assertThat(result.warnings()).anySatisfy(warning ->
            assertThat(warning).contains("Skipped invalid classpath entry"));
    }

    @Test
    void invalid_path_throws_from_pathOf_factory() {
        List<String> warnings = new ArrayList<>();
        Function<String, Path> throwing = s -> {
            throw new InvalidPathException(s, "synthetic");
        };

        Optional<Path> result = ClassPathResolver.resolveEntry("C:\\valid\\lib.jar", warnings, throwing);

        assertThat(result).isEmpty();
        assertThat(warnings).anySatisfy(w -> assertThat(w).contains("Skipped invalid classpath entry"));
    }
}
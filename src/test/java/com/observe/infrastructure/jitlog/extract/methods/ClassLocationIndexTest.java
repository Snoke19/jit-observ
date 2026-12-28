package com.observe.infrastructure.jitlog.extract.methods;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.assertj.core.api.Assertions.assertThat;

class ClassLocationIndexTest {

    @TempDir
    Path tempDir;

    @Test
    void unreadable_archive_reports_a_warning_and_finds_no_class() throws IOException {
        Path brokenJar = Files.writeString(tempDir.resolve("broken.jar"), "not a zip archive");
        ClassLocationIndex index = new ClassLocationIndex(List.of(brokenJar.toString()));

        assertThat(index.contains("com.example.Foo")).isFalse();
        assertThat(index.warnings()).singleElement().satisfies(warning ->
            assertThat(warning).contains("broken.jar"));
    }

    @Test
    void repeated_access_to_the_same_archive_reports_a_single_warning() throws IOException {
        Path brokenJar = Files.writeString(tempDir.resolve("broken.jar"), "not a zip archive");
        ClassLocationIndex index = new ClassLocationIndex(List.of(brokenJar.toString()));

        assertThat(index.contains("com.example.Foo")).isFalse();
        assertThat(index.contains("com.example.Bar")).isFalse();
        assertThat(index.contains("com.example.Foo")).isFalse();

        assertThat(index.warnings()).hasSize(1);
    }

    @Test
    void readable_archive_without_the_class_reports_no_warning() throws IOException {
        Path jar = tempDir.resolve("lib.jar");
        try (ZipOutputStream zip = new ZipOutputStream(Files.newOutputStream(jar))) {
            zip.putNextEntry(new ZipEntry("com/example/Other.class"));
            zip.closeEntry();
        }
        ClassLocationIndex index = new ClassLocationIndex(List.of(jar.toString()));

        assertThat(index.contains("com.example.Foo")).isFalse();
        assertThat(index.warnings()).isEmpty();
    }

    @Test
    void readable_archive_containing_the_class_finds_it_without_warnings() throws IOException {
        Path jar = tempDir.resolve("lib.jar");
        try (ZipOutputStream zip = new ZipOutputStream(Files.newOutputStream(jar))) {
            zip.putNextEntry(new ZipEntry("com/example/Foo.class"));
            zip.closeEntry();
        }
        ClassLocationIndex index = new ClassLocationIndex(List.of(jar.toString()));

        assertThat(index.contains("com.example.Foo")).isTrue();
        assertThat(index.warnings()).isEmpty();
    }
}

package com.observe.infrastructure.jitlog.parser;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.MockedStatic;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mockStatic;

class JitLogPathsTest {
    @TempDir
    Path directory;

    @Test
    void distinguishes_files_directories_and_missing_paths() throws IOException {
        Path file = Files.createFile(directory.resolve("log.xml"));
        Path missing = directory.resolve("missing");

        assertThat(JitLogPaths.isFile(file)).isTrue();
        assertThat(JitLogPaths.isDirectory(file)).isFalse();
        assertThat(JitLogPaths.isDirectory(directory)).isTrue();
        assertThat(JitLogPaths.isFile(directory)).isFalse();
        assertThat(JitLogPaths.isFileOrDirectory(file)).isTrue();
        assertThat(JitLogPaths.isFileOrDirectory(directory)).isTrue();
        assertThat(JitLogPaths.isFileOrDirectory(missing)).isFalse();
        assertThat(JitLogPaths.isFile(missing)).isFalse();
        assertThat(JitLogPaths.isDirectory(missing)).isFalse();
    }

    @Test
    void treats_unreadable_files_and_directories_as_unavailable() {
        Path file = Path.of("unreadable.log");
        Path dir = Path.of("unreadable-dir");
        try (MockedStatic<Files> fs = mockStatic(Files.class)) {
            fs.when(() -> Files.isRegularFile(file)).thenReturn(true);
            fs.when(() -> Files.isReadable(file)).thenReturn(false);
            fs.when(() -> Files.isDirectory(dir)).thenReturn(true);
            fs.when(() -> Files.isReadable(dir)).thenReturn(false);

            assertThat(JitLogPaths.isFile(file)).isFalse();
            assertThat(JitLogPaths.isDirectory(dir)).isFalse();
            assertThat(JitLogPaths.isFileOrDirectory(file)).isFalse();
            assertThat(JitLogPaths.isFileOrDirectory(dir)).isFalse();
        }
    }

    @Test
    void requires_readability_even_for_the_right_file_kind() {
        Path file = Path.of("readable.log");
        Path dir = Path.of("readable-dir");
        try (MockedStatic<Files> fs = mockStatic(Files.class)) {
            fs.when(() -> Files.isRegularFile(file)).thenReturn(true);
            fs.when(() -> Files.isReadable(file)).thenReturn(true);
            fs.when(() -> Files.isDirectory(dir)).thenReturn(true);
            fs.when(() -> Files.isReadable(dir)).thenReturn(true);

            assertThat(JitLogPaths.isFile(file)).isTrue();
            assertThat(JitLogPaths.isDirectory(dir)).isTrue();
            // A readable regular file is not a directory and vice versa.
            assertThat(JitLogPaths.isDirectory(file)).isFalse();
            assertThat(JitLogPaths.isFile(dir)).isFalse();
        }
    }

    @Test
    void recognizes_absolute_syntax_on_any_os() {
        assertThat(JitLogPaths.isAbsolute("C:\\app\\classes")).isTrue();
        assertThat(JitLogPaths.isAbsolute("C:/app/classes")).isTrue();
        assertThat(JitLogPaths.isAbsolute("\\\\server\\share\\dir")).isTrue();
        assertThat(JitLogPaths.isAbsolute("//server/share/dir")).isTrue();
        assertThat(JitLogPaths.isAbsolute("/home/alex/classes")).isTrue();
        assertThat(JitLogPaths.isAbsolute("/")).isTrue();
    }

    @Test
    void rejects_relative_and_drive_relative_syntax() {
        assertThat(JitLogPaths.isAbsolute("target/classes")).isFalse();
        assertThat(JitLogPaths.isAbsolute("./libs")).isFalse();
        assertThat(JitLogPaths.isAbsolute("libs\\a.jar")).isFalse();
        assertThat(JitLogPaths.isAbsolute("C:users\\alex")).isFalse();
        assertThat(JitLogPaths.isAbsolute("")).isFalse();
    }
}

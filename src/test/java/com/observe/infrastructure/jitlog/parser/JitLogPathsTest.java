package com.observe.infrastructure.jitlog.parser;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;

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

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
}

package com.observe.domain.jitlog.util;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;

class ReadablePathsTest {
    @TempDir
    Path directory;

    @Test
    void distinguishes_files_directories_and_missing_paths() throws IOException {
        Path file = Files.createFile(directory.resolve("log.xml"));
        Path missing = directory.resolve("missing");

        assertThat(ReadablePaths.isFile(file)).isTrue();
        assertThat(ReadablePaths.isDirectory(file)).isFalse();
        assertThat(ReadablePaths.isDirectory(directory)).isTrue();
        assertThat(ReadablePaths.isFile(directory)).isFalse();
        assertThat(ReadablePaths.isFileOrDirectory(file)).isTrue();
        assertThat(ReadablePaths.isFileOrDirectory(directory)).isTrue();
        assertThat(ReadablePaths.isFileOrDirectory(missing)).isFalse();
    }
}

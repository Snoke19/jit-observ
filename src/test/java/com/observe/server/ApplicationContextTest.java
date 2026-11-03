package com.observe.server;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ApplicationContextTest {

    @TempDir
    private Path tempDir;

    @Test
    void database_path_is_locked_for_one_process() throws Exception {
        Path database = tempDir.resolve("app.db");
        ApplicationContext first = new ApplicationContext(database, tempDir.resolve("store-a"));
        try {
            assertThatThrownBy(() -> new ApplicationContext(database, tempDir.resolve("store-b")))
                .isInstanceOf(IOException.class);
        } finally {
            first.close();
        }

        ApplicationContext reopened = new ApplicationContext(database, tempDir.resolve("store-b"));
        try {
            assertThat(Files.exists(database)).isTrue();
        } finally {
            reopened.close();
        }
    }
}

package com.observe.session.file_store.internal;

import com.observe.domain.session.file_store.internal.AtomicFileMover;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class AtomicFileMoverTest {

    @TempDir
    private Path tempDir;

    private final AtomicFileMover mover = new AtomicFileMover();

    @Test
    void write_creates_new_target_file() throws IOException {
        Path target = tempDir.resolve("report.json");

        Path written = mover.write(target, out -> out.write(bytes("first")));

        assertThat(written).isEqualTo(target);
        assertThat(Files.readString(target)).isEqualTo("first");
        assertThat(fileNames()).containsExactly("report.json");
    }

    @Test
    void write_replaces_existing_target_file() throws IOException {
        Path target = tempDir.resolve("report.json");
        Files.writeString(target, "old");

        Path written = mover.write(target, out -> out.write(bytes("new")));

        assertThat(written).isEqualTo(target);
        assertThat(Files.readString(target)).isEqualTo("new");
        assertThat(fileNames()).containsExactly("report.json");
    }

    @Test
    void failed_write_keeps_existing_target_and_removes_temp_file() throws IOException {
        Path target = tempDir.resolve("report.json");
        Files.writeString(target, "old");

        assertThatThrownBy(() -> mover.write(target, out -> {
            out.write(bytes("partially written"));
            throw new IOException("disk full");
        })).isInstanceOf(IOException.class).hasMessage("disk full");

        assertThat(Files.readString(target)).isEqualTo("old");
        assertThat(fileNames()).containsExactly("report.json");
    }

    @Test
    void runtime_failure_during_write_keeps_existing_target_and_removes_temp_file() throws IOException {
        Path target = tempDir.resolve("report.json");
        Files.writeString(target, "old");

        assertThatThrownBy(() -> mover.write(target, out -> {
            out.write(bytes("partially written"));
            throw new IllegalStateException("serializer bug");
        })).isInstanceOf(IllegalStateException.class).hasMessage("serializer bug");

        assertThat(Files.readString(target)).isEqualTo("old");
        assertThat(fileNames()).containsExactly("report.json");
    }

    @Test
    void failed_write_of_new_target_creates_no_target_and_removes_temp_file() throws IOException {
        Path target = tempDir.resolve("report.json");

        assertThatThrownBy(() -> mover.write(target, out -> {
            out.write(bytes("partially written"));
            throw new IOException("disk full");
        })).isInstanceOf(IOException.class);

        assertThat(target).doesNotExist();
        assertThat(fileNames()).isEmpty();
    }

    private static byte[] bytes(String text) {
        return text.getBytes(StandardCharsets.UTF_8);
    }

    private List<String> fileNames() throws IOException {
        try (Stream<Path> entries = Files.list(tempDir)) {
            return entries.map(entry -> entry.getFileName().toString()).sorted().toList();
        }
    }
}

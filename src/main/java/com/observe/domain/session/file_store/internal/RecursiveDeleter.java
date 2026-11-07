package com.observe.domain.session.file_store.internal;

import lombok.extern.slf4j.Slf4j;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.stream.Stream;

/**
 * Recursive directory deletion with an explicit failure policy:
 * STRICT propagates the first failure; BEST_EFFORT logs and continues.
 */
@Slf4j
public final class RecursiveDeleter {

    public enum Mode {STRICT, BEST_EFFORT}

    private RecursiveDeleter() {
    }

    public static void delete(Path dir, Mode mode) throws IOException {
        if (dir == null || !Files.exists(dir)) return;

        try (Stream<Path> walk = Files.walk(dir)) {
            walk.sorted(Comparator.comparingInt(Path::getNameCount).reversed())
                .forEach(path -> deleteOne(path, mode));
        } catch (IOException | UncheckedIOException e) {
            if (mode == Mode.STRICT) {
                throw e;
            }
            log.warn("Failed to traverse directory: {}", dir, e);
        }
    }

    private static void deleteOne(Path path, Mode mode) {
        try {
            Files.deleteIfExists(path);
        } catch (IOException e) {
            if (mode == Mode.STRICT) {
                throw new UncheckedIOException("Failed to delete: " + path, e);
            }
            log.warn("Failed to delete: {}", path, e);
        }
    }
}
package com.observe.domain.session.file_store.internal;

import java.io.BufferedOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.*;
import java.util.Objects;

/**
 * Writes to a temp file in the destination directory, then moves it into place.
 * Atomic where the filesystem supports it; retries briefly on Windows where a
 * reader may momentarily hold an exclusive handle on the target.
 */
public final class AtomicFileMover {

    private static final int MAX_ATTEMPTS = 3;

    @FunctionalInterface
    public interface ContentWriter {
        void writeTo(OutputStream out) throws IOException;
    }

    public Path write(Path target, ContentWriter writer) throws IOException {
        Objects.requireNonNull(target, "target");
        Path dir = target.getParent();
        Path tmp = Files.createTempFile(dir, target.getFileName() + "-", ".tmp");

        try {
            try (OutputStream out = new BufferedOutputStream(Files.newOutputStream(tmp))) {
                writer.writeTo(out);
            }
            moveWithRetry(tmp, target);
            return target;
        } finally {
            deleteQuietly(tmp);
        }
    }

    private static void moveWithRetry(Path from, Path to) throws IOException {
        IOException lastFailure = null;

        for (int attempt = 0; attempt < MAX_ATTEMPTS; attempt++) {
            try {
                move(from, to);
                return;
            } catch (AccessDeniedException e) {
                lastFailure = e;
                backOff(attempt, e);
            }
        }
        throw lastFailure;
    }

    private static void move(Path from, Path to) throws IOException {
        try {
            Files.move(from, to, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } catch (AtomicMoveNotSupportedException e) {
            Files.move(from, to, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    private static void backOff(int attempt, IOException cause) throws IOException {
        try {
            Thread.sleep(10L << attempt);
        } catch (InterruptedException ie) {
            Thread.currentThread().interrupt();
            throw cause;
        }
    }

    private static void deleteQuietly(Path path) {
        try {
            Files.deleteIfExists(path);
        } catch (IOException ignored) {
            // Temp file cleanup is best-effort; the move either succeeded or threw.
        }
    }
}
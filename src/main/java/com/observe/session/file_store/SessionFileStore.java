package com.observe.session.file_store;

import com.observe.shared.io.ExclusiveFileLock;
import lombok.extern.slf4j.Slf4j;

import java.io.*;
import java.nio.file.*;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicBoolean;

@Slf4j
public final class SessionFileStore implements Closeable {

    private static final String LOCK_FILE = ".jit-observ.lock";

    private final boolean ownsRoot;
    private final SessionPaths paths;
    private final Thread shutdownHook;
    private final ExclusiveFileLock lock;
    private final AtomicBoolean closed = new AtomicBoolean(false);

    private SessionFileStore(Path root, boolean ownsRoot) throws IOException {
        this.paths = new SessionPaths(root.toAbsolutePath().normalize());
        this.ownsRoot = ownsRoot;

        Files.createDirectories(paths.root());
        this.lock = ExclusiveFileLock.acquire(paths.root().resolve(LOCK_FILE));

        if (ownsRoot) {
            this.shutdownHook = new Thread(this::close, "session-store-cleanup-" + paths.root().getFileName());
            Runtime.getRuntime().addShutdownHook(this.shutdownHook);
        } else {
            this.shutdownHook = null;
        }
    }

    public static SessionFileStore initTempFolder() throws IOException {
        return new SessionFileStore(Files.createTempDirectory("jit-observ-"), true);
    }

    public static SessionFileStore atPath(Path root) throws IOException {
        return new SessionFileStore(root, false);
    }

    public Path root() {
        return paths.root();
    }

    /**
     * Writes a slot file using a temp-file + move strategy: atomic where the
     * filesystem supports it, not fsynced. The caller supplies the write logic
     * via {@link SlotWriter}.
     */
    public Path write(String sessionId, FileSlot slot, SlotWriter writer) throws IOException {
        Objects.requireNonNull(slot, "slot");
        Objects.requireNonNull(writer, "writer");
        checkOpen();

        Path dir = ensureSessionDir(sessionId);
        Path dest = dir.resolve(slot.filename());
        Path tmp = Files.createTempFile(dir, slot.filename() + "-", ".tmp");

        try {
            try (OutputStream out = new BufferedOutputStream(Files.newOutputStream(tmp))) {
                writer.writeTo(out);
            }
            atomicMove(tmp, dest);
            return dest;
        } finally {
            silentDelete(tmp);
        }
    }

    public Optional<Path> find(String sessionId, FileSlot slot) {
        Objects.requireNonNull(slot, "slot");
        checkOpen();

        Path file = paths.slotFile(sessionId, slot);
        return Files.isRegularFile(file) ? Optional.of(file) : Optional.empty();
    }

    public String relativePath(String sessionId, FileSlot slot) {
        return paths.relativePath(sessionId, slot);
    }

    public void delete(String sessionId) {
        checkOpen();
        deleteRecursively(paths.sessionDir(sessionId), true);
    }

    @Override
    public void close() {
        if (closed.compareAndSet(false, true)) {
            lock.close();
            if (ownsRoot) {
                deleteRecursively(paths.root(), false);
            }
            tryDeregisterShutdownHook();
        }
    }

    private void checkOpen() {
        if (closed.get()) {
            throw new IllegalStateException("SessionFileStore is closed");
        }
    }

    private Path ensureSessionDir(String sessionId) throws IOException {
        Path dir = paths.sessionDir(sessionId);
        Files.createDirectories(dir);
        return dir;
    }

    /**
     * Attempts an atomic move with a brief back-off on Windows where
     * a reader may briefly hold an exclusive handle on the target.
     */
    private static void atomicMove(Path from, Path to) throws IOException {
        IOException last = null;

        for (int attempt = 0; attempt < 3; attempt++) {
            try {
                Files.move(from, to, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
                return;
            } catch (AtomicMoveNotSupportedException | FileAlreadyExistsException e) {
                // Filesystem cannot replace atomically — fall back to a plain replace.
                Files.move(from, to, StandardCopyOption.REPLACE_EXISTING);
                return;
            } catch (AccessDeniedException e) {
                last = e;
                try {
                    Thread.sleep(10L << attempt);
                } catch (InterruptedException ie) {
                    Thread.currentThread().interrupt();
                    throw e;
                }
            }
        }

        throw Objects.requireNonNull(last);
    }

    private static void silentDelete(Path path) {
        try {
            Files.deleteIfExists(path);
        } catch (IOException e) {
            log.warn("Failed to delete temporary file: {}", path, e);
        }
    }

    private void tryDeregisterShutdownHook() {
        if (shutdownHook == null) return;
        try {
            Runtime.getRuntime().removeShutdownHook(shutdownHook);
        } catch (IllegalStateException ignored) {
            // JVM shutdown already in progress; hook has run or is running.
        }
    }

    private static void deleteRecursively(Path dir, boolean failFast) {
        if (!Files.exists(dir)) return;

        try (var walk = Files.walk(dir)) {
            walk.sorted((a, b) -> Integer.compare(b.getNameCount(), a.getNameCount()))
                .forEach(path -> {
                    try {
                        Files.deleteIfExists(path);
                    } catch (IOException e) {
                        if (failFast) throw new UncheckedIOException("Failed to delete: " + path, e);
                        log.error("Failed to delete: {}", path, e);
                    }
                });
        } catch (IOException e) {
            if (failFast) throw new UncheckedIOException("Failed to walk directory: " + dir, e);
            log.error("Failed to walk directory: {}", dir, e);
        }
    }
}
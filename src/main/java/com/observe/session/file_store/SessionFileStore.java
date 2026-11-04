package com.observe.session.file_store;

import com.observe.session.file_store.internal.AtomicFileMover;
import com.observe.session.file_store.internal.RecursiveDeleter;
import com.observe.session.file_store.internal.SessionPathResolver;
import com.observe.shared.io.ExclusiveFileLock;
import lombok.extern.slf4j.Slf4j;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicBoolean;

@Slf4j
public final class SessionFileStore implements SessionStore {

    private static final String LOCK_FILE = ".jit-observ.lock";

    private final boolean ownsRoot;
    private final SessionPathResolver paths;
    private final Thread shutdownHook;
    private final ExclusiveFileLock lock;
    private final AtomicFileMover fileMover;
    private final AtomicBoolean closed = new AtomicBoolean(false);

    public SessionFileStore(Path root, boolean ownsRoot, ExclusiveFileLock lock, AtomicFileMover fileMover) {
        this.ownsRoot = ownsRoot;
        this.paths = new SessionPathResolver(root);
        this.lock = Objects.requireNonNull(lock, "lock");
        this.fileMover = Objects.requireNonNull(fileMover, "fileMover");
        this.shutdownHook = ownsRoot ? new Thread(this::closeQuietly, "session-store-cleanup-" + paths.root().getFileName()) : null;
    }

    public static SessionFileStore initTempFolder() throws IOException {
        return open(Files.createTempDirectory("jit-observ-"), true);
    }

    public static SessionFileStore atPath(Path root) throws IOException {
        return open(root, false);
    }

    private static SessionFileStore open(Path root, boolean ownsRoot) throws IOException {
        Path normalized = root.toAbsolutePath().normalize();
        Files.createDirectories(normalized);
        ExclusiveFileLock lock = ExclusiveFileLock.acquire(normalized.resolve(LOCK_FILE));
        try {
            SessionFileStore store = new SessionFileStore(normalized, ownsRoot, lock, new AtomicFileMover());
            store.registerShutdownHook();
            return store;
        } catch (RuntimeException e) {
            lock.close();
            throw e;
        }
    }

    public Path root() {
        return paths.root();
    }

    @Override
    public Path write(String sessionId, FileSlot slot, SlotWriter writer) throws IOException {
        Objects.requireNonNull(slot, "slot");
        Objects.requireNonNull(writer, "writer");
        checkOpen();

        Path dir = paths.sessionDir(sessionId);
        Files.createDirectories(dir);
        return fileMover.write(paths.slotFile(sessionId, slot), writer::writeTo);
    }

    @Override
    public Optional<Path> find(String sessionId, FileSlot slot) {
        Objects.requireNonNull(slot, "slot");
        checkOpen();

        Path file = paths.slotFile(sessionId, slot);
        return Files.isRegularFile(file) ? Optional.of(file) : Optional.empty();
    }

    @Override
    public String relativePath(String sessionId, FileSlot slot) {
        return paths.relativePath(sessionId, slot);
    }

    @Override
    public void delete(String sessionId) {
        checkOpen();
        try {
            RecursiveDeleter.delete(paths.sessionDir(sessionId), RecursiveDeleter.Mode.STRICT);
        } catch (UncheckedIOException e) {
            throw new UncheckedIOException("Failed to delete session: " + sessionId, e.getCause());
        } catch (IOException e) {
            throw new UncheckedIOException("Failed to delete session: " + sessionId, e);
        }
    }

    @Override
    public void close() {
        if (!closed.compareAndSet(false, true)) {
            return;
        }

        deregisterShutdownHook();
        lock.close();

        if (ownsRoot) {
            try {
                RecursiveDeleter.delete(paths.root(), RecursiveDeleter.Mode.BEST_EFFORT);
            } catch (IOException e) {
                log.error("Failed to clean up store root: {}", paths.root(), e);
            }
        }
    }

    private void registerShutdownHook() {
        if (shutdownHook != null) {
            Runtime.getRuntime().addShutdownHook(shutdownHook);
        }
    }

    private void deregisterShutdownHook() {
        if (shutdownHook == null) return;
        try {
            Runtime.getRuntime().removeShutdownHook(shutdownHook);
            log.debug("Deregistered shutdown hook for store root: {}", paths.root());
        } catch (IllegalStateException ignored) {
            log.debug("Shutdown hook deregistration skipped — JVM shutdown already in progress for store root: {}", paths.root());
        }
    }

    private void closeQuietly() {
        try {
            close();
        } catch (RuntimeException e) {
            log.error("Unexpected error during shutdown cleanup", e);
        }
    }

    private void checkOpen() {
        if (closed.get()) {
            throw new IllegalStateException("SessionFileStore is closed");
        }
    }
}
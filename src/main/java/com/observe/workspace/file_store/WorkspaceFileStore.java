package com.observe.workspace.file_store;

import com.observe.analysis.model.AnalysisReport;
import com.observe.shared.io.ExclusiveFileLock;
import com.observe.workspace.file_store.serialization.ReportSerializer;
import lombok.extern.slf4j.Slf4j;

import java.io.*;
import java.nio.file.*;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicBoolean;

@Slf4j
public final class WorkspaceFileStore implements Closeable {

    private static final String LOCK_FILE = ".jit-observ.lock";

    private final Path root;
    private final boolean ownsRoot;
    private final Thread shutdownHook;
    private final AtomicBoolean closed = new AtomicBoolean(false);
    private final Object promotionLock = new Object();
    private final ExclusiveFileLock lock;

    private WorkspaceFileStore(Path root, boolean ownsRoot) throws IOException {
        this.root = root.toAbsolutePath().normalize();
        this.ownsRoot = ownsRoot;

        Files.createDirectories(this.root);

        // One process owns a data directory: reconciliation and uploads assume no concurrent writer.
        this.lock = ExclusiveFileLock.acquire(this.root.resolve(LOCK_FILE));

        if (ownsRoot) {
            this.shutdownHook = new Thread(this::close, "workspace-cleanup-" + this.root.getFileName());
            Runtime.getRuntime().addShutdownHook(this.shutdownHook);
        } else {
            this.shutdownHook = null;
        }
    }

    public static WorkspaceFileStore initTempFolder() throws IOException {
        return new WorkspaceFileStore(Files.createTempDirectory("jit-observ-"), true);
    }

    public static WorkspaceFileStore atPath(Path root) throws IOException {
        return new WorkspaceFileStore(root, false);
    }

    public Path root() {
        return root;
    }

    public Path save(String sessionId, FileSlot slot, ReportSerializer serializer, AnalysisReport report) throws IOException {
        Objects.requireNonNull(slot, "slot");
        Objects.requireNonNull(serializer, "serializer");
        Objects.requireNonNull(report, "report");
        checkOpen();

        Path dir = createSessionDir(sessionId);
        Path dest = dir.resolve(slot.filename());
        Path tmp = Files.createTempFile(dir, slot.filename() + "-", ".tmp");

        try {
            try (OutputStream out = new BufferedOutputStream(Files.newOutputStream(tmp))) {
                serializer.write(report, out);
            }
            atomicMove(tmp, dest);
            return dest;
        } finally {
            // A successful move removes tmp; on any failure (checked or unchecked) it is discarded.
            silentDelete(tmp);
        }
    }

    public Optional<Path> find(String sessionId, FileSlot slot) {
        Objects.requireNonNull(slot, "slot");
        checkOpen();

        Path file = sessionDir(sessionId).resolve(slot.filename());
        return Files.isRegularFile(file) ? Optional.of(file) : Optional.empty();
    }

    public Path promoteStagedDir(String stagingId, String sessionId) throws IOException {
        checkOpen();

        // Promotions are rare; serialize the check-and-move for the single-process deployment.
        synchronized (promotionLock) {
            Path from = sessionDir(stagingId);
            if (!Files.isDirectory(from)) {
                throw new IOException("No staged directory to promote: " + stagingId);
            }

            Path to = sessionDir(sessionId);
            if (from.equals(to)) {
                throw new IOException("Staging id and target id are the same: " + stagingId);
            }
            if (Files.exists(to)) {
                throw new IOException("Target session directory already exists: " + sessionId);
            }

            atomicMove(from, to);
            return to;
        }
    }

    public void deleteSession(String sessionId) {
        checkOpen();
        deleteRecursively(sessionDir(sessionId), true);
    }

    public String relativePath(String sessionId, FileSlot slot) {
        return root.relativize(sessionDir(sessionId).resolve(slot.filename())).toString();
    }

    @Override
    public void close() {
        if (closed.compareAndSet(false, true)) {
            lock.close();
            doCleanup();
            tryDeregisterShutdownHook();
        }
    }

    private void checkOpen() {
        if (closed.get()) {
            throw new IllegalStateException("Workspace is already closed");
        }
    }

    private Path createSessionDir(String sessionId) throws IOException {
        Path dir = sessionDir(sessionId);
        Files.createDirectories(dir);
        return dir;
    }

    private Path sessionDir(String sessionId) {
        if (sessionId == null || sessionId.isBlank()) {
            throw new IllegalArgumentException("Session ID must not be null or blank");
        }

        if (sessionId.contains("/") || sessionId.contains("\\")) {
            throw new IllegalArgumentException("Session ID must not contain path separators: " + sessionId);
        }

        Path dir = root.resolve(sessionId).normalize();

        if (dir.equals(root) || !dir.startsWith(root)) {
            throw new IllegalArgumentException("Session ID resolves outside workspace: " + sessionId);
        }

        return dir;
    }

    private static void atomicMove(Path from, Path to) throws IOException {
        IOException last = null;

        for (int attempt = 0; attempt < 3; attempt++) {
            try {
                Files.move(from, to, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
                return;
            } catch (AtomicMoveNotSupportedException | FileAlreadyExistsException e) {
                // The filesystem cannot replace atomically; only then fall back to a plain replace.
                Files.move(from, to, StandardCopyOption.REPLACE_EXISTING);
                return;
            } catch (AccessDeniedException e) {
                // Windows may briefly deny the rename while a reader or scanner holds the target.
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

    private void doCleanup() {
        if (ownsRoot) {
            deleteRecursively(root, false);
        }
    }

    private void tryDeregisterShutdownHook() {
        if (shutdownHook == null) {
            return;
        }

        try {
            Runtime.getRuntime().removeShutdownHook(shutdownHook);
        } catch (IllegalStateException ignored) {
            // JVM shutdown is already in progress; the hook is running or has run.
        }
    }

    private static void deleteRecursively(Path dir, boolean failFast) {
        if (dir == null || !Files.exists(dir)) {
            return;
        }

        try (var walk = Files.walk(dir)) {
            walk.sorted((a, b) -> Integer.compare(b.getNameCount(), a.getNameCount()))
                .forEach(path -> {
                    try {
                        Files.deleteIfExists(path);
                    } catch (IOException e) {
                        if (failFast) {
                            throw new UncheckedIOException("Failed to delete: " + path, e);
                        }
                        log.error("Failed to delete temporary file: {}", path, e);
                    }
                });
        } catch (IOException e) {
            if (failFast) {
                throw new UncheckedIOException("Failed to delete directory: " + dir, e);
            }
            log.error("Error while deleting directory: {}", dir, e);
        }
    }
}
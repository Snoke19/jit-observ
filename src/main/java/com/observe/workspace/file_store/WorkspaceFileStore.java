package com.observe.workspace.file_store;

import com.observe.analysis.model.AnalysisReport;
import com.observe.workspace.file_store.serialization.ReportSerializer;
import lombok.extern.slf4j.Slf4j;

import java.io.*;
import java.nio.file.*;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicBoolean;

@Slf4j
public final class WorkspaceFileStore implements Closeable {

    private final Path root;
    private final boolean ownsRoot;
    private final AtomicBoolean closed = new AtomicBoolean(false);
    private final Thread shutdownHook;

    private WorkspaceFileStore(Path root, boolean ownsRoot) throws IOException {
        this.root = root.toAbsolutePath().normalize();
        this.ownsRoot = ownsRoot;

        Files.createDirectories(this.root);

        this.shutdownHook = new Thread(this::doCleanup, "workspace-cleanup-" + this.root.getFileName());
        Runtime.getRuntime().addShutdownHook(this.shutdownHook);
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

    /**
     * Saves {@code content} into a {@link FileSlot.Single} for {@code sessionId}.
     *
     * <p>The filename comes from the slot — no caller input, no validation needed.
     * Uses write-then-rename so a partially written file is never visible at the
     * destination path.
     *
     * @return the final path of the saved file
     */
    public Path save(String sessionId, FileSlot.Single slot, ReportSerializer serializer, AnalysisReport report) throws IOException {
        Objects.requireNonNull(slot, "slot");
        Objects.requireNonNull(serializer, "serializer");
        Objects.requireNonNull(report, "report");
        checkOpen();

        Path dir = createSessionDir(sessionId);
        Path dest = dir.resolve(slot.filename());
        Path tmp = Files.createTempFile(dir, slot.key() + "-", ".tmp");

        try {
            try (OutputStream out = new BufferedOutputStream(Files.newOutputStream(tmp))) {
                serializer.write(report, out);
            }
            atomicMove(tmp, dest);
            return dest;
        } catch (IOException e) {
            silentDelete(tmp);
            throw e;
        }
    }

    /**
     * Saves {@code content} into a {@link FileSlot.Multi} for {@code sessionId}.
     *
     * <p>The filename is sanitised (path traversal stripped) and validated against
     * the slot's extension allowlist before anything is written.
     *
     * @return the final path of the saved file
     */
    public Path save(String sessionId, FileSlot.Multi slot, String filename, InputStream content)
        throws IOException {
        Objects.requireNonNull(slot, "slot must not be null");
        Objects.requireNonNull(filename, "filename must not be null");
        Objects.requireNonNull(content, "content must not be null");
        checkOpen();

        Path safeName = Path.of(filename).getFileName();
        if (safeName == null) {
            throw new IllegalArgumentException("Invalid filename: " + filename);
        }

        slot.validateFilename(safeName.toString());

        Path dir = createSessionDir(sessionId).resolve(slot.subdirectory());
        Files.createDirectories(dir);
        Path dest = dir.resolve(safeName);
        Path tmp = Files.createTempFile(dir, slot.key() + "-", ".tmp");

        try {
            Files.copy(content, tmp, StandardCopyOption.REPLACE_EXISTING);
            atomicMove(tmp, dest);
            return dest;
        } catch (IOException e) {
            silentDelete(tmp);
            throw e;
        }
    }

    public Optional<Path> find(String sessionId, FileSlot.Single slot) {
        Path file = sessionDir(sessionId).resolve(slot.filename());
        return Files.exists(file) ? Optional.of(file) : Optional.empty();
    }

    public List<Path> list(String sessionId, FileSlot.Multi slot) throws IOException {
        Path dir = sessionDir(sessionId).resolve(slot.subdirectory());

        if (!Files.isDirectory(dir)) {
            return List.of();
        }

        try (var entries = Files.list(dir)) {
            return entries.filter(Files::isRegularFile).toList();
        }
    }

    /**
     * Moves a staged session directory to its final, content-addressed location.
     *
     * <p>The upload id (hash of its bytes) is unavailable until writing completes,
     * so the file lands in a staging directory first and is promoted here.
     *
     * @return the session directory under the final id
     */
    public Path promoteStagedDir(String stagingId, String sessionId) throws IOException {
        checkOpen();

        Path from = sessionDir(stagingId);
        if (!Files.isDirectory(from)) {
            throw new IOException("No staged directory to promote: " + stagingId);
        }

        Path to = sessionDir(sessionId);
        if (from.equals(to)) {
            throw new IOException("Staging id and target id are the same: " + stagingId);
        }

        deleteRecursively(to);
        atomicMove(from, to);
        return to;
    }

    public void deleteSession(String sessionId) {
        deleteRecursively(sessionDir(sessionId));
    }

    public String relativePath(String sessionId, FileSlot.Single slot) {
        return root.relativize(sessionDir(sessionId).resolve(slot.filename())).toString();
    }

    /**
     * Releases this workspace. If this instance owns the root, the directory tree
     * is deleted. The shutdown hook is deregistered. Subsequent calls are no-ops.
     */
    @Override
    public void close() {
        if (closed.compareAndSet(false, true)) {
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
        try {
            Files.move(from, to, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } catch (AtomicMoveNotSupportedException | AccessDeniedException e) {
            moveWithRetry(from, to);
        }
    }

    private static void moveWithRetry(Path from, Path to) throws IOException {
        IOException last = null;

        for (int attempt = 0; attempt < 3; attempt++) {
            try {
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

    private void doCleanup() {
        if (ownsRoot) {
            deleteRecursively(root);
        }
    }

    private void tryDeregisterShutdownHook() {
        try {
            Runtime.getRuntime().removeShutdownHook(shutdownHook);
        } catch (IllegalStateException exp) {
            log.error("Shutdown hook already removed", exp);
        }
    }

    private static void deleteRecursively(Path dir) {
        if (dir == null || !Files.exists(dir)) {
            return;
        }

        try (var walk = Files.walk(dir)) {
            walk.sorted((a, b) -> Integer.compare(b.getNameCount(), a.getNameCount()))
                .forEach(path -> {
                    try {
                        Files.deleteIfExists(path);
                    } catch (IOException exp) {
                        log.error("Failed to delete temporary file: {}", path, exp);
                    }
                });

        } catch (IOException e) {
            log.error("Error while deleting directory: {}", dir, e);
        }
    }
}
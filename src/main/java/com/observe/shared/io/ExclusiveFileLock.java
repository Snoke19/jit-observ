package com.observe.shared.io;

import lombok.extern.slf4j.Slf4j;

import java.io.Closeable;
import java.io.IOException;
import java.nio.channels.FileChannel;
import java.nio.channels.FileLock;
import java.nio.channels.OverlappingFileLockException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Exclusive lock for a data directory, backed by an OS file lock.
 *
 * <p>The lock is advisory: it excludes other JVMs that use the same lock file.
 * On a filesystem that cannot take the lock (some network shares), acquisition
 * fails with {@link IOException} and the caller must not start.
 */
@Slf4j
public final class ExclusiveFileLock implements Closeable {

    private final Path lockFile;
    private final FileChannel channel;
    private final FileLock lock;
    private final AtomicBoolean closed = new AtomicBoolean(false);

    private ExclusiveFileLock(Path lockFile, FileChannel channel, FileLock lock) {
        this.lockFile = lockFile;
        this.channel = channel;
        this.lock = lock;
    }

    public static ExclusiveFileLock acquire(Path lockFile) throws IOException {
        Objects.requireNonNull(lockFile, "lockFile");
        Path absolute = lockFile.toAbsolutePath().normalize();
        Path parent = absolute.getParent();
        if (parent != null) {
            Files.createDirectories(parent);
        }

        FileChannel channel = FileChannel.open(absolute,
            StandardOpenOption.CREATE, StandardOpenOption.WRITE);
        try {
            FileLock lock = channel.tryLock();
            if (lock == null) {
                throw new IOException("Already locked by another process: " + absolute);
            }
            return new ExclusiveFileLock(absolute, channel, lock);
        } catch (OverlappingFileLockException e) {
            channel.close();
            throw new IOException("Already locked by this process: " + absolute, e);
        } catch (IOException e) {
            channel.close();
            throw e;
        }
    }

    @Override
    public void close() {
        if (!closed.compareAndSet(false, true)) {
            return;
        }

        try {
            lock.release();
        } catch (IOException e) {
            log.warn("Failed to release lock: {}", lockFile, e);
        }
        try {
            channel.close();
        } catch (IOException e) {
            log.warn("Failed to close lock file: {}", lockFile, e);
        }
    }
}

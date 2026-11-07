package com.observe.session.file_store.internal;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.observe.domain.session.file_store.internal.RecursiveDeleter;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.MockedStatic;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Spliterator;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;
import java.util.stream.Stream;
import java.util.stream.StreamSupport;

import static com.observe.domain.session.file_store.internal.RecursiveDeleter.Mode.BEST_EFFORT;
import static com.observe.domain.session.file_store.internal.RecursiveDeleter.Mode.STRICT;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.mockStatic;

class RecursiveDeleterTest {

    @TempDir
    Path tempDir;

    private final Logger logger = (Logger) LoggerFactory.getLogger(RecursiveDeleter.class);
    private final ListAppender<ILoggingEvent> logs = new ListAppender<>();

    @AfterEach
    void stopCapturingLogs() {
        logger.detachAppender(logs);
        logs.stop();
    }

    @Test
    void deletesRecursivelyInBothModes() throws IOException {
        for (RecursiveDeleter.Mode mode : RecursiveDeleter.Mode.values()) {
            Path root = Files.createDirectories(tempDir.resolve(mode.name()).resolve("nested"));
            Files.writeString(root.resolve("file.txt"), "data");
            Path deletionRoot = root.getParent();

            RecursiveDeleter.delete(deletionRoot, mode);

            assertThat(deletionRoot).doesNotExist();
        }
    }

    @Test
    void individualDeleteFailurePropagatesInStrictMode() throws IOException {
        Path root = Files.createDirectory(tempDir.resolve("strict-delete"));
        Path file = root.resolve("file.txt");
        startCapturingLogs();

        try (MockedStatic<Files> files = mockStatic(Files.class, CALLS_REAL_METHODS)) {
            files.when(() -> Files.walk(root)).thenReturn(Stream.of(root, file));
            files.when(() -> Files.deleteIfExists(file)).thenThrow(new IOException("denied"));
            Files.writeString(file, "data");

            assertThatThrownBy(() -> RecursiveDeleter.delete(root, STRICT))
                .isInstanceOf(UncheckedIOException.class)
                .hasMessageContaining(file.toString());
        }

        assertThat(logs.list).isEmpty();
    }

    @Test
    void individualDeleteFailureIsLoggedAndCleanupContinuesInBestEffortMode() throws IOException {
        Path root = Files.createDirectory(tempDir.resolve("best-effort-delete"));
        Path file = root.resolve("file.txt");
        startCapturingLogs();

        try (MockedStatic<Files> files = mockStatic(Files.class, CALLS_REAL_METHODS)) {
            files.when(() -> Files.walk(root)).thenReturn(Stream.of(root, file));
            files.when(() -> Files.deleteIfExists(file)).thenThrow(new IOException("denied"));
            Files.writeString(file, "data");

            RecursiveDeleter.delete(root, BEST_EFFORT);
        }

        assertThat(logs.list).hasSize(2);
        assertThat(logs.list).allSatisfy(event -> assertThat(event.getLevel()).isEqualTo(Level.WARN));
        assertThat(logs.list.get(0).getFormattedMessage()).contains(file.toString());
        assertThat(logs.list.get(1).getFormattedMessage()).contains(root.toString());
    }

    @Test
    void traversalFailurePropagatesAndClosesStreamInStrictMode() throws IOException {
        Path root = Files.createDirectory(tempDir.resolve("strict-traversal"));
        AtomicBoolean closed = new AtomicBoolean();
        startCapturingLogs();

        try (MockedStatic<Files> files = mockStatic(Files.class, CALLS_REAL_METHODS)) {
            files.when(() -> Files.walk(root)).thenReturn(failingWalk(closed));

            assertThatThrownBy(() -> RecursiveDeleter.delete(root, STRICT))
                .isInstanceOf(UncheckedIOException.class)
                .hasMessageContaining("traversal failed");
        }

        assertThat(closed).isTrue();
        assertThat(logs.list).isEmpty();
    }

    @Test
    void traversalFailureIsLoggedAndDoesNotAbortBestEffortMode() throws IOException {
        Path root = Files.createDirectory(tempDir.resolve("best-effort-traversal"));
        AtomicBoolean closed = new AtomicBoolean();
        startCapturingLogs();

        try (MockedStatic<Files> files = mockStatic(Files.class, CALLS_REAL_METHODS)) {
            files.when(() -> Files.walk(root)).thenReturn(failingWalk(closed));

            RecursiveDeleter.delete(root, BEST_EFFORT);
        }

        assertThat(closed).isTrue();
        assertThat(logs.list).singleElement()
            .satisfies(event -> {
                assertThat(event.getLevel()).isEqualTo(Level.WARN);
                assertThat(event.getFormattedMessage()).contains(root.toString());
                assertThat(event.getThrowableProxy().getMessage()).contains("traversal failed");
            });
    }

    private void startCapturingLogs() {
        logs.start();
        logger.addAppender(logs);
    }

    private static Stream<Path> failingWalk(AtomicBoolean closed) {
        Spliterator<Path> spliterator = new Spliterator<>() {
            @Override
            public boolean tryAdvance(Consumer<? super Path> action) {
                throw new UncheckedIOException(new IOException("traversal failed"));
            }

            @Override
            public Spliterator<Path> trySplit() {
                return null;
            }

            @Override
            public long estimateSize() {
                return Long.MAX_VALUE;
            }

            @Override
            public int characteristics() {
                return 0;
            }
        };
        return StreamSupport.stream(spliterator, false).onClose(() -> closed.set(true));
    }
}

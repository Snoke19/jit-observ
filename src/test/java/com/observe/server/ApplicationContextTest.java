package com.observe.server;

import com.observe.domain.session.SessionService;
import com.observe.domain.session.file_store.SessionFileStore;
import com.observe.shared.io.ExclusiveFileLock;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.MockedConstruction;
import org.mockito.MockedStatic;
import org.mockito.exceptions.base.MockitoException;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.SQLException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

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

    @Test
    void releases_database_lock_when_initialization_fails_before_store_creation() throws Exception {
        Path database = tempDir.resolve("corrupt.db");
        Files.writeString(database, "not a SQLite database");

        assertThatThrownBy(() -> new ApplicationContext(database, tempDir.resolve("store")))
            .isInstanceOf(SQLException.class);

        assertDatabaseLockCanBeAcquired(database);
    }

    @Test
    void releases_database_lock_when_initialization_fails_after_store_creation() throws Exception {
        Path database = tempDir.resolve("app.db");
        Path storeRoot = Files.createDirectory(tempDir.resolve("store"));
        SessionFileStore store = mock(SessionFileStore.class);
        when(store.root()).thenReturn(storeRoot);
        IllegalStateException initializationFailure = new IllegalStateException("forced initialization failure");

        try (MockedStatic<SessionFileStore> stores = mockStatic(SessionFileStore.class);
             MockedConstruction<SessionService> services = mockConstruction(
                 SessionService.class, (mock, context) -> {
                     throw initializationFailure;
                 })) {
            stores.when(() -> SessionFileStore.atPath(storeRoot)).thenReturn(store);

            assertThatThrownBy(() -> new ApplicationContext(database, storeRoot))
                .isInstanceOf(MockitoException.class)
                .satisfies(failure -> assertThat(failure.getCause()).isSameAs(initializationFailure));
        }

        verify(store).close();
        assertDatabaseLockCanBeAcquired(database);
    }

    @Test
    void releases_database_lock_and_preserves_initialization_failure_when_store_cleanup_fails() throws Exception {
        Path database = tempDir.resolve("app.db");
        Path storeRoot = Files.createDirectory(tempDir.resolve("store"));
        SessionFileStore store = mock(SessionFileStore.class);
        when(store.root()).thenReturn(storeRoot);
        IllegalStateException initializationFailure = new IllegalStateException("forced initialization failure");
        IllegalStateException cleanupFailure = new IllegalStateException("forced store close failure");
        doThrow(cleanupFailure).when(store).close();

        try (MockedStatic<SessionFileStore> stores = mockStatic(SessionFileStore.class);
             MockedConstruction<SessionService> services = mockConstruction(
                 SessionService.class, (mock, context) -> {
                     throw initializationFailure;
                 })) {
            stores.when(() -> SessionFileStore.atPath(storeRoot)).thenReturn(store);

            assertThatThrownBy(() -> new ApplicationContext(database, storeRoot))
                .isInstanceOf(MockitoException.class)
                .satisfies(failure -> {
                    assertThat(failure.getCause()).isSameAs(initializationFailure);
                    assertThat(failure.getSuppressed()).contains(cleanupFailure);
                });
        }

        verify(store).close();
        assertDatabaseLockCanBeAcquired(database);
    }

    private static void assertDatabaseLockCanBeAcquired(Path database) throws IOException {
        Path lockPath = database.resolveSibling(database.getFileName() + ".lock");
        try (ExclusiveFileLock ignored = ExclusiveFileLock.acquire(lockPath)) {
            assertThat(Files.exists(lockPath)).isTrue();
        }
    }
}

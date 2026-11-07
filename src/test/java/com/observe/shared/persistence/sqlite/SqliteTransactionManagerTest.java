package com.observe.shared.persistence.sqlite;

import com.observe.domain.workspace.model.Workspace;
import com.observe.domain.workspace.repository.WorkspaceRepository;
import com.observe.shared.persistence.jdbc.JdbcTemplate;
import com.observe.shared.transaction.TransactionException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.InOrder;

import java.nio.file.Path;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import java.util.function.Supplier;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@DisplayName("SqliteTransactionManager")
class SqliteTransactionManagerTest {

    @TempDir
    private Path tempDir;

    @Test
    @DisplayName("commits and returns the result when the work succeeds")
    void commits_when_work_succeeds() throws SQLException {
        SqliteDataSource dataSource = newDatabase();
        SqliteTransactionManager transactions = new SqliteTransactionManager(dataSource);
        JdbcTemplate jdbc = new JdbcTemplate(transactions);

        String result = transactions.execute(() -> {
            insert(jdbc, "a");
            return "done";
        });

        assertThat(result).isEqualTo("done");
        assertThat(ids(new JdbcTemplate(dataSource))).containsExactly("a");
    }

    @Test
    @DisplayName("rolls back and rethrows the original exception when the work fails")
    void rolls_back_when_work_throws() throws SQLException {
        SqliteDataSource dataSource = newDatabase();
        SqliteTransactionManager transactions = new SqliteTransactionManager(dataSource);
        JdbcTemplate jdbc = new JdbcTemplate(transactions);

        Throwable thrown = catchThrowable(() -> transactions.execute(() -> {
            insert(jdbc, "a");
            throw new IllegalStateException("boom");
        }));

        assertThat(thrown).isInstanceOf(IllegalStateException.class).hasMessage("boom");
        assertThat(ids(new JdbcTemplate(dataSource))).isEmpty();
    }

    @Test
    @DisplayName("the transaction connection is shared only while work runs; outside, each call gets a closed-after connection")
    void connection_is_shared_only_inside_the_transaction() throws SQLException {
        SqliteTransactionManager transactions = new SqliteTransactionManager(newDatabase());

        List<Connection> outside = new ArrayList<>();
        withCurrentConnection(transactions, outside::add);
        assertThat(isOpen(outside.get(0))).isFalse();

        transactions.execute(() -> {
            List<Connection> inside = new ArrayList<>();
            withCurrentConnection(transactions, inside::add);
            withCurrentConnection(transactions, inside::add);
            assertThat(inside.get(1)).isSameAs(inside.get(0));
            assertThat(isOpen(inside.get(0))).isTrue();
            return null;
        });
    }

    @Test
    @DisplayName("work sees its own uncommitted writes; other connections do not until commit")
    void work_uses_one_uncommitted_connection() throws SQLException {
        SqliteDataSource dataSource = newDatabase();
        SqliteTransactionManager transactions = new SqliteTransactionManager(dataSource);
        JdbcTemplate jdbc = new JdbcTemplate(transactions);
        JdbcTemplate otherConnection = new JdbcTemplate(dataSource);

        transactions.execute(() -> {
            insert(jdbc, "a");
            assertThat(ids(jdbc)).containsExactly("a");
            assertThat(ids(otherConnection)).isEmpty();
            return null;
        });

        assertThat(ids(otherConnection)).containsExactly("a");
    }

    @Test
    @DisplayName("repository work uses the transaction connection and rolls back with it")
    void repository_work_participates_in_the_transaction() throws SQLException {
        SqliteDataSource dataSource = newDatabase();
        try (Connection connection = dataSource.openConnection()) {
            LiquibaseMigrator.migrate(connection);
        }
        SqliteTransactionManager transactions = new SqliteTransactionManager(dataSource);
        WorkspaceRepository workspaces = new WorkspaceRepository(new JdbcTemplate(transactions));
        Workspace workspace = Workspace.of(UUID.randomUUID(), "transactional", null, Instant.now());
        RuntimeException failure = new IllegalStateException("rollback repository save");

        assertThat(catchThrowable(() -> transactions.execute(() -> {
            workspaces.save(workspace);
            throw failure;
        }))).isSameAs(failure);

        assertThat(new WorkspaceRepository(new JdbcTemplate(dataSource)).findById(workspace.id().toString())).isEmpty();
    }

    @Test
    @DisplayName("nested REQUIRED work joins the outer transaction and commits with it")
    void nested_required_work_joins_the_outer_transaction() throws SQLException {
        SqliteDataSource dataSource = newDatabase();
        SqliteTransactionManager transactions = new SqliteTransactionManager(dataSource);
        JdbcTemplate jdbc = new JdbcTemplate(transactions);

        transactions.execute(() -> {
            insert(jdbc, "outer");
            List<Connection> seen = new ArrayList<>();
            withCurrentConnection(transactions, seen::add);
            transactions.executeWithoutResult(() -> {
                insert(jdbc, "inner");
                withCurrentConnection(transactions, seen::add);
            });
            assertThat(seen.get(1)).isSameAs(seen.get(0));
            return null;
        });

        assertThat(ids(new JdbcTemplate(dataSource))).containsExactly("inner", "outer");
    }

    @Test
    @DisplayName("an exception from nested work propagates and the outer transaction rolls back")
    void nested_failure_propagates_and_rolls_back_everything() throws SQLException {
        SqliteDataSource dataSource = newDatabase();
        SqliteTransactionManager transactions = new SqliteTransactionManager(dataSource);
        JdbcTemplate jdbc = new JdbcTemplate(transactions);
        IllegalStateException nestedFailure = new IllegalStateException("nested");

        Throwable thrown = catchThrowable(() -> transactions.execute(() -> {
            insert(jdbc, "outer");
            transactions.execute(() -> {
                insert(jdbc, "inner");
                throw nestedFailure;
            });
            return null;
        }));

        assertThat(thrown).isSameAs(nestedFailure);
        assertThat(ids(new JdbcTemplate(dataSource))).isEmpty();
    }

    @Test
    @DisplayName("a nested failure that the caller swallows still prevents the commit")
    void swallowed_nested_failure_prevents_commit() throws SQLException {
        SqliteDataSource dataSource = newDatabase();
        SqliteTransactionManager transactions = new SqliteTransactionManager(dataSource);
        JdbcTemplate jdbc = new JdbcTemplate(transactions);

        Throwable thrown = catchThrowable(() -> transactions.execute(() -> {
            insert(jdbc, "outer");
            try {
                transactions.execute(() -> {
                    insert(jdbc, "inner");
                    throw new IllegalStateException("nested");
                });
            } catch (IllegalStateException expected) {
                // The caller chooses to continue. The transaction must still not commit.
            }
            return null;
        }));

        assertThat(thrown).isInstanceOf(TransactionException.class).hasMessageContaining("nested operation failed");
        assertThat(ids(new JdbcTemplate(dataSource))).isEmpty();
    }

    @Test
    @DisplayName("the rollback-only mark does not leak into the next transaction on the same thread")
    void rollback_only_mark_is_cleared_after_the_transaction() throws SQLException {
        SqliteDataSource dataSource = newDatabase();
        SqliteTransactionManager transactions = new SqliteTransactionManager(dataSource);
        JdbcTemplate jdbc = new JdbcTemplate(transactions);

        Throwable thrown = catchThrowable(() -> transactions.execute(() -> {
            try {
                transactions.execute(() -> {
                    throw new IllegalStateException("nested");
                });
            } catch (IllegalStateException expected) {
                // swallowed on purpose
            }
            return null;
        }));
        assertThat(thrown).isInstanceOf(TransactionException.class);
        transactions.execute(() -> {
            insert(jdbc, "next");
            return null;
        });

        assertThat(ids(new JdbcTemplate(dataSource))).containsExactly("next");
    }

    @Test
    @DisplayName("a transaction on one thread neither sees nor joins the transaction of another thread")
    void transaction_is_not_visible_to_other_threads() throws SQLException {
        SqliteDataSource dataSource = newDatabase();
        SqliteTransactionManager transactions = new SqliteTransactionManager(dataSource);
        JdbcTemplate jdbc = new JdbcTemplate(transactions);

        transactions.execute(() -> {
            insert(jdbc, "a");
            List<String> seenOnOtherThread = CompletableFuture.supplyAsync(() -> ids(jdbc)).join();
            assertThat(seenOnOtherThread).isEmpty();
            return null;
        });

        assertThat(ids(jdbc)).containsExactly("a");
    }

    @Test
    @DisplayName("concurrent transactions on two threads run on separate connections and finish independently")
    void concurrent_transactions_are_independent() throws Exception {
        SqliteDataSource dataSource = newDatabase();
        SqliteTransactionManager transactions = new SqliteTransactionManager(dataSource);
        JdbcTemplate jdbc = new JdbcTemplate(transactions);
        CountDownLatch otherStarted = new CountDownLatch(1);
        AtomicReference<Connection> mainConnection = new AtomicReference<>();
        AtomicReference<Connection> otherConnection = new AtomicReference<>();
        ExecutorService executor = Executors.newSingleThreadExecutor();
        try {
            Future<Throwable> other = executor.submit(() -> {
                otherStarted.countDown();
                return catchThrowable(() -> transactions.execute(() -> {
                    withCurrentConnection(transactions, otherConnection::set);
                    insert(jdbc, "b");
                    throw new IllegalStateException("b fails");
                }));
            });

            transactions.execute(() -> {
                withCurrentConnection(transactions, mainConnection::set);
                insert(jdbc, "a");
                awaitLatch(otherStarted);
                return null;
            });

            assertThat(other.get(10, TimeUnit.SECONDS))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("b fails");
        } finally {
            executor.shutdownNow();
        }

        assertThat(mainConnection.get()).isNotSameAs(otherConnection.get());
        assertThat(ids(new JdbcTemplate(dataSource))).containsExactly("a");
    }

    @Test
    @DisplayName("transactions take the write lock when they start (BEGIN IMMEDIATE)")
    void transaction_takes_the_write_lock_when_it_starts() throws SQLException {
        SqliteDataSource dataSource = newDatabase();
        SqliteTransactionManager transactions = new SqliteTransactionManager(dataSource);
        JdbcTemplate jdbc = new JdbcTemplate(transactions);

        transactions.execute(() -> {
            assertThat(writeFromAnotherConnectionFails(dataSource)).isTrue();
            return null;
        });

        assertThat(writeFromAnotherConnectionFails(dataSource)).isFalse();
        assertThat(ids(jdbc)).containsExactly("other");
    }

    @Test
    @DisplayName("a failed transaction leaves the manager usable on the same thread")
    void manager_is_usable_after_a_failed_transaction() throws SQLException {
        SqliteDataSource dataSource = newDatabase();
        SqliteTransactionManager transactions = new SqliteTransactionManager(dataSource);
        JdbcTemplate jdbc = new JdbcTemplate(transactions);

        Throwable thrown = catchThrowable(() -> transactions.execute(() -> {
            throw new IllegalStateException("first attempt fails");
        }));
        assertThat(thrown).isInstanceOf(IllegalStateException.class).hasMessage("first attempt fails");
        transactions.execute(() -> {
            insert(jdbc, "second");
            return null;
        });

        assertThat(ids(new JdbcTemplate(dataSource))).containsExactly("second");
    }

    // Connection lifecycle, with a mocked connection so each step and its order can be observed.

    @Test
    @DisplayName("success: begins, commits and closes the connection, without touching auto-commit afterwards")
    void success_commits_and_closes() throws SQLException {
        Connection connection = mock(Connection.class);
        SqliteTransactionManager transactions = new SqliteTransactionManager(mockDataSource(connection));

        String result = transactions.execute(() -> "ok");

        assertThat(result).isEqualTo("ok");
        InOrder order = inOrder(connection);
        order.verify(connection).setAutoCommit(false);
        order.verify(connection).commit();
        order.verify(connection).close();
        verify(connection, never()).rollback();
        verify(connection, never()).setAutoCommit(true);
    }

    @Test
    @DisplayName("business failure: rolls back, closes the connection and rethrows the same exception")
    void business_failure_rolls_back_and_closes() throws SQLException {
        Connection connection = mock(Connection.class);
        SqliteTransactionManager transactions = new SqliteTransactionManager(mockDataSource(connection));
        RuntimeException failure = new IllegalStateException("boom");

        assertThatThrownBy(() -> transactions.execute(() -> {
            throw failure;
        })).isSameAs(failure);

        InOrder order = inOrder(connection);
        order.verify(connection).setAutoCommit(false);
        order.verify(connection).rollback();
        order.verify(connection).close();
        verify(connection, never()).commit();
        verify(connection, never()).setAutoCommit(true);
    }

    @Test
    @DisplayName("a rollback-only transaction is rolled back, never committed, and its connection is closed")
    void rollback_only_transaction_is_rolled_back_not_committed() throws SQLException {
        Connection connection = mock(Connection.class);
        SqliteTransactionManager transactions = new SqliteTransactionManager(mockDataSource(connection));

        assertThatThrownBy(() -> transactions.execute(() -> {
            try {
                transactions.execute(() -> {
                    throw new IllegalStateException("nested");
                });
            } catch (IllegalStateException expected) {
                // swallowed on purpose
            }
            return "ok";
        })).isInstanceOf(TransactionException.class);

        verify(connection).rollback();
        verify(connection, never()).commit();
        verify(connection, never()).setAutoCommit(true);
        verify(connection).close();
    }

    @Test
    @DisplayName("a failed rollback is attached as suppressed to the original exception, and the connection is still closed")
    void rollback_failure_is_suppressed_and_connection_still_closed() throws SQLException {
        Connection connection = mock(Connection.class);
        SQLException rollbackFailure = new SQLException("rollback failed");
        doThrow(rollbackFailure).when(connection).rollback();
        SqliteTransactionManager transactions = new SqliteTransactionManager(mockDataSource(connection));
        RuntimeException original = new IllegalStateException("original");

        Throwable thrown = catchThrowable(() -> transactions.execute(() -> {
            throw original;
        }));

        assertThat(thrown).isSameAs(original);
        assertThat(thrown.getSuppressed()).containsExactly(rollbackFailure);
        verify(connection).close();
    }

    @Test
    @DisplayName("a failed rollback never leads to a commit and never restores auto-commit, which would commit the partial work")
    void rollback_failure_never_commits_or_restores_auto_commit() throws SQLException {
        Connection connection = mock(Connection.class);
        doThrow(new SQLException("rollback failed")).when(connection).rollback();
        SqliteTransactionManager transactions = new SqliteTransactionManager(mockDataSource(connection));

        assertThatThrownBy(() -> transactions.execute(() -> {
            throw new IllegalStateException("boom");
        })).isInstanceOf(IllegalStateException.class).hasMessage("boom");

        verify(connection, never()).commit();
        verify(connection, never()).setAutoCommit(true);
        verify(connection).close();
    }

    @Test
    @DisplayName("a failed commit is rolled back, the connection is closed, and the failure is reported as TransactionException")
    void commit_failure_rolls_back_and_reports_transaction_exception() throws SQLException {
        Connection connection = mock(Connection.class);
        SQLException commitFailure = new SQLException("commit failed");
        doThrow(commitFailure).when(connection).commit();
        SqliteTransactionManager transactions = new SqliteTransactionManager(mockDataSource(connection));

        assertThatThrownBy(() -> transactions.execute(() -> "ok"))
            .isInstanceOf(TransactionException.class)
            .hasMessage("Failed to commit transaction; outcome may be uncertain")
            .hasCause(commitFailure);

        InOrder order = inOrder(connection);
        order.verify(connection).commit();
        order.verify(connection).rollback();
        order.verify(connection).close();
        verify(connection, never()).setAutoCommit(true);
    }

    @Test
    @DisplayName("rollback failure during commit cleanup is suppressed and cannot commit")
    void rollback_failure_during_commit_cleanup_is_suppressed() throws SQLException {
        Connection connection = mock(Connection.class);
        SQLException commitFailure = new SQLException("commit failed");
        SQLException rollbackFailure = new SQLException("rollback failed");
        doThrow(commitFailure).when(connection).commit();
        doThrow(rollbackFailure).when(connection).rollback();
        SqliteTransactionManager transactions = new SqliteTransactionManager(mockDataSource(connection));

        Throwable thrown = catchThrowable(() -> transactions.execute(() -> "result"));

        assertThat(thrown)
            .isInstanceOf(TransactionException.class)
            .hasMessage("Failed to commit transaction; outcome may be uncertain")
            .hasCause(commitFailure)
            .satisfies(failure -> assertThat(failure.getSuppressed()).containsExactly(rollbackFailure));
        verify(connection, never()).setAutoCommit(true);
        verify(connection).close();
    }

    @Test
    @DisplayName("an Error from the callback is rethrown unchanged after rollback")
    void callback_error_is_rethrown_unchanged() throws SQLException {
        Connection connection = mock(Connection.class);
        SqliteTransactionManager transactions = new SqliteTransactionManager(mockDataSource(connection));
        AssertionError failure = new AssertionError("fatal callback failure");

        assertThatThrownBy(() -> transactions.execute(() -> {
            throw failure;
        })).isSameAs(failure);

        verify(connection).rollback();
        verify(connection, never()).commit();
        verify(connection).close();
    }

    @Test
    @DisplayName("a failed rollback during Error cleanup is suppressed without replacing the Error")
    void rollback_failure_does_not_replace_callback_error() throws SQLException {
        Connection connection = mock(Connection.class);
        SQLException rollbackFailure = new SQLException("rollback failed");
        doThrow(rollbackFailure).when(connection).rollback();
        SqliteTransactionManager transactions = new SqliteTransactionManager(mockDataSource(connection));
        AssertionError failure = new AssertionError("fatal callback failure");

        assertThatThrownBy(() -> transactions.execute(() -> {
            throw failure;
        })).isSameAs(failure);

        assertThat(failure.getSuppressed()).containsExactly(rollbackFailure);
        verify(connection, never()).commit();
        verify(connection, never()).setAutoCommit(true);
        verify(connection).close();
    }

    @Test
    @DisplayName("a close failure does not hide the business exception, which is rethrown with the close failure suppressed")
    void close_failure_does_not_hide_the_business_exception() throws SQLException {
        Connection connection = mock(Connection.class);
        SQLException closeFailure = new SQLException("close failed");
        doThrow(closeFailure).when(connection).close();
        SqliteTransactionManager transactions = new SqliteTransactionManager(mockDataSource(connection));
        RuntimeException original = new IllegalStateException("business failure");

        Throwable thrown = catchThrowable(() -> transactions.execute(() -> {
            throw original;
        }));

        assertThat(thrown).isSameAs(original);
        assertThat(thrown.getSuppressed()).containsExactly(closeFailure);
    }

    @Test
    @DisplayName("a close failure after a successful commit is reported without attempting rollback")
    void close_failure_after_commit_is_reported() throws SQLException {
        Connection connection = mock(Connection.class);
        SQLException closeFailure = new SQLException("close failed");
        doThrow(closeFailure).when(connection).close();
        SqliteTransactionManager transactions = new SqliteTransactionManager(mockDataSource(connection));

        assertThatThrownBy(() -> transactions.execute(() -> "committed"))
            .isInstanceOf(TransactionException.class)
            .hasMessage("Transaction completed but failed to close its connection")
            .hasCause(closeFailure);
        verify(connection).commit();
        verify(connection, never()).rollback();
    }

    @Test
    @DisplayName("a failed begin closes the connection, skips the work, and never rolls back or commits")
    void begin_failure_closes_connection_and_skips_work() throws SQLException {
        Connection connection = mock(Connection.class);
        doThrow(new SQLException("cannot begin")).when(connection).setAutoCommit(false);
        SqliteTransactionManager transactions = new SqliteTransactionManager(mockDataSource(connection));
        AtomicBoolean ran = new AtomicBoolean();

        assertThatThrownBy(() -> transactions.execute(() -> {
            ran.set(true);
            return null;
        }))
            .isInstanceOf(TransactionException.class)
            .hasMessage("Failed to begin transaction")
            .hasCauseInstanceOf(SQLException.class);

        assertThat(ran).isFalse();
        verify(connection, never()).commit();
        verify(connection, never()).rollback();
        verify(connection).close();
    }

    @Test
    @DisplayName("the thread's transaction context is cleared on every failure path, so the next call on the thread is not joined")
    void context_is_cleared_on_every_failure_path() throws SQLException {
        Connection businessFailure = mock(Connection.class);
        assertContextClearedAfter(businessFailure, () -> {
            throw new IllegalStateException("boom");
        });

        Connection rollbackFailure = mock(Connection.class);
        doThrow(new SQLException("rollback failed")).when(rollbackFailure).rollback();
        assertContextClearedAfter(rollbackFailure, () -> {
            throw new IllegalStateException("boom");
        });

        Connection commitFailure = mock(Connection.class);
        doThrow(new SQLException("commit failed")).when(commitFailure).commit();
        assertContextClearedAfter(commitFailure, () -> "ok");

        Connection closeFailure = mock(Connection.class);
        doThrow(new SQLException("close failed")).when(closeFailure).close();
        assertContextClearedAfter(closeFailure, () -> "ok");
    }

    /**
     * Runs one transaction that ends on any path, then checks that the thread is outside a transaction. A
     * thread still bound to the old transaction would route {@code withConnection} to the old connection
     * and skip the data source.
     */
    private static void assertContextClearedAfter(Connection connection, Supplier<?> work) throws SQLException {
        SqliteDataSource dataSource = mockDataSource(connection);
        SqliteTransactionManager transactions = new SqliteTransactionManager(dataSource);
        try {
            transactions.execute(work);
        } catch (RuntimeException expected) {
            // Some scenarios fail on purpose. The check below is what this test asserts.
        }

        transactions.withConnection(open -> {
            assertThat(open).isNotNull();
            return null;
        });

        verify(dataSource).withConnection(any());
    }

    @Test
    @DisplayName("a connection that cannot be opened is reported and the work never runs")
    void open_failure_skips_the_work() throws SQLException {
        SqliteDataSource dataSource = mock(SqliteDataSource.class);
        when(dataSource.openConnection()).thenThrow(new SQLException("no database"));
        SqliteTransactionManager transactions = new SqliteTransactionManager(dataSource);
        AtomicBoolean ran = new AtomicBoolean();

        assertThatThrownBy(() -> transactions.execute(() -> {
            ran.set(true);
            return null;
        }))
            .isInstanceOf(TransactionException.class)
            .hasMessage("Failed to run transaction")
            .hasCauseInstanceOf(SQLException.class);

        assertThat(ran).isFalse();
    }

    // Helpers

    private SqliteDataSource newDatabase() throws SQLException {
        SqliteDataSource dataSource = new SqliteDataSource(tempDir.resolve("tx.db"));
        dataSource.initialize();
        try (Connection connection = dataSource.openConnection(); Statement statement = connection.createStatement()) {
            statement.execute("CREATE TABLE items (id TEXT PRIMARY KEY)");
        }
        return dataSource;
    }

    private static SqliteDataSource mockDataSource(Connection connection) throws SQLException {
        SqliteDataSource dataSource = mock(SqliteDataSource.class);
        when(dataSource.openConnection()).thenReturn(connection);
        return dataSource;
    }

    private static void insert(JdbcTemplate jdbc, String id) {
        jdbc.update("INSERT INTO items (id) VALUES (?)", ps -> ps.setString(1, id));
    }

    private static List<String> ids(JdbcTemplate jdbc) {
        return jdbc.queryForList("SELECT id FROM items ORDER BY id", ps -> {
        }, rs -> rs.getString("id"));
    }

    private static boolean isOpen(Connection connection) {
        try {
            return !connection.isClosed();
        } catch (SQLException e) {
            throw new IllegalStateException(e);
        }
    }

    /**
     * Hands the connection the calling thread would use right now (the transaction's, or a new one)
     * to {@code use}. The connection is never returned, so the caller never owns it.
     */
    private static void withCurrentConnection(SqliteTransactionManager transactions, Consumer<Connection> use) {
        try {
            transactions.withConnection(connection -> {
                use.accept(connection);
                return null;
            });
        } catch (SQLException e) {
            throw new IllegalStateException(e);
        }
    }

    private static void awaitLatch(CountDownLatch latch) {
        try {
            if (!latch.await(10, TimeUnit.SECONDS)) {
                throw new IllegalStateException("timed out waiting for the other thread");
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        }
    }

    /**
     * Attempts a write on a fresh connection without waiting for locks; true when it is blocked.
     */
    private static boolean writeFromAnotherConnectionFails(SqliteDataSource dataSource) {
        try (Connection other = dataSource.openConnection(); Statement statement = other.createStatement()) {
            statement.execute("PRAGMA busy_timeout = 0");
            statement.executeUpdate("INSERT INTO items (id) VALUES ('other')");
            return false;
        } catch (SQLException e) {
            return true;
        }
    }
}

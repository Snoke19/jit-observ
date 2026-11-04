package com.observe.shared.persistence.sqlite;

import com.observe.shared.persistence.jdbc.ConnectionProvider;
import com.observe.shared.transaction.TransactionException;
import com.observe.shared.transaction.TransactionManager;
import lombok.extern.slf4j.Slf4j;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.Objects;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * JDBC transaction manager for SQLite.
 *
 * <p>Each transaction runs on one connection from {@link SqliteDataSource}. While the work runs, the
 * connection is bound to the calling thread, and {@link ConnectionProvider#withConnection} hands it to
 * any statement issued on that thread. Outside a transaction, the provider opens a new connection for
 * each call, as {@link SqliteDataSource} does.
 *
 * <p>State is kept per instance and per thread. Two instances never share a transaction, and a
 * transaction on one thread is invisible to every other thread.
 *
 * <p>This class is the only place that begins, commits, and rolls back SQLite transactions. Services
 * see it as {@link TransactionManager}. The JDBC template sees it only as a {@link ConnectionProvider}
 * and never learns that a transaction exists.
 */
@Slf4j
public final class SqliteTransactionManager implements TransactionManager, ConnectionProvider {

    private final SqliteDataSource dataSource;
    private final ThreadLocal<ActiveTransaction> active = new ThreadLocal<>();

    public SqliteTransactionManager(SqliteDataSource dataSource) {
        this.dataSource = Objects.requireNonNull(dataSource, "dataSource");
    }

    @Override
    public <T> T execute(Supplier<T> work) {
        Objects.requireNonNull(work, "work");

        ActiveTransaction current = active.get();
        if (current != null) {
            return joinTransaction(current, work);
        }
        return runInNewTransaction(work);
    }

    @Override
    public <T> T withConnection(Function<Connection, T> work) throws SQLException {
        Objects.requireNonNull(work, "work");

        ActiveTransaction current = active.get();
        if (current != null) {
            return work.apply(current.connection);
        }
        return dataSource.withConnection(work);
    }

    private static <T> T joinTransaction(ActiveTransaction transaction, Supplier<T> work) {
        try {
            return work.get();
        } catch (RuntimeException | Error e) {
            transaction.markRollbackOnly();
            throw e;
        }
    }

    private <T> T runInNewTransaction(Supplier<T> work) {
        try (Connection connection = dataSource.openConnection()) {
            boolean originalAutoCommit = connection.getAutoCommit();
            connection.setAutoCommit(false);
            ActiveTransaction transaction = new ActiveTransaction(connection);
            active.set(transaction);
            try {
                T result = work.get();
                if (transaction.isRollbackOnly()) {
                    throw new TransactionException(
                        "Transaction rolled back: a nested operation failed, so the transaction cannot commit");
                }
                connection.commit();
                return result;
            } catch (SQLException e) {
                TransactionException failure = new TransactionException("Failed to commit transaction", e);
                rollback(connection, failure);
                throw failure;
            } catch (RuntimeException | Error e) {
                rollback(connection, e);
                throw e;
            } finally {
                active.remove();
                restoreAutoCommit(connection, originalAutoCommit);
            }
        } catch (SQLException e) {
            throw new TransactionException("Failed to run transaction", e);
        }
    }

    private static void rollback(Connection connection, Throwable original) {
        try {
            connection.rollback();
        } catch (SQLException rollbackFailure) {
            original.addSuppressed(rollbackFailure);
            log.error("Transaction rollback failed", rollbackFailure);
        }
    }

    private static void restoreAutoCommit(Connection connection, boolean autoCommit) {
        try {
            connection.setAutoCommit(autoCommit);
        } catch (SQLException e) {
            log.warn("Failed to restore auto-commit before closing connection", e);
        }
    }

    private static final class ActiveTransaction {

        private final Connection connection;
        private boolean rollbackOnly;

        ActiveTransaction(Connection connection) {
            this.connection = connection;
        }

        void markRollbackOnly() {
            rollbackOnly = true;
        }

        boolean isRollbackOnly() {
            return rollbackOnly;
        }
    }
}

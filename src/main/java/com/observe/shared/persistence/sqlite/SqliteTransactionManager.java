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
        Connection connection = openConnection();
        T result;
        try {
            result = runOn(connection, work);
        } catch (RuntimeException | Error failure) {
            closeAfterFailure(connection, failure);
            throw failure;
        }
        closeAfterCommit(connection);
        return result;
    }

    private Connection openConnection() {
        try {
            return dataSource.openConnection();
        } catch (SQLException e) {
            throw new TransactionException("Failed to run transaction", e);
        }
    }

    private <T> T runOn(Connection connection, Supplier<T> work) {
        begin(connection);
        ActiveTransaction transaction = new ActiveTransaction(connection);
        active.set(transaction);
        try {
            T result = work.get();
            if (transaction.isRollbackOnly()) {
                throw new TransactionException(
                    "Transaction rolled back: a nested operation failed, so the transaction cannot commit");
            }
            commit(connection);
            return result;
        } catch (RuntimeException | Error failure) {
            // Covers a failed commit too. The transaction is still open on the connection, so roll it back.
            rollback(connection, failure);
            throw failure;
        } finally {
            active.remove();
        }
    }

    private static void begin(Connection connection) {
        try {
            connection.setAutoCommit(false);
        } catch (SQLException e) {
            throw new TransactionException("Failed to begin transaction", e);
        }
    }

    private static void commit(Connection connection) {
        try {
            connection.commit();
        } catch (SQLException e) {
            throw new TransactionException("Failed to commit transaction", e);
        }
    }

    private static void rollback(Connection connection, Throwable original) {
        try {
            connection.rollback();
        } catch (SQLException rollbackFailure) {
            original.addSuppressed(rollbackFailure);
            log.error("Transaction rollback failed; the connection will be closed to discard it", rollbackFailure);
        }
    }

    private static void closeAfterFailure(Connection connection, Throwable original) {
        try {
            connection.close();
        } catch (SQLException closeFailure) {
            original.addSuppressed(closeFailure);
            log.error("Failed to close connection after a failed transaction", closeFailure);
        }
    }

    private static void closeAfterCommit(Connection connection) {
        try {
            connection.close();
        } catch (SQLException closeFailure) {
            log.error("Transaction committed, but closing its connection failed", closeFailure);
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

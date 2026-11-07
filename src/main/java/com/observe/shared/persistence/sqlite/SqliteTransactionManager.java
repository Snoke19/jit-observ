package com.observe.shared.persistence.sqlite;

import com.observe.shared.persistence.PersistenceExceptionTranslator;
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

    @Override
    public PersistenceExceptionTranslator exceptionTranslator() {
        return dataSource.exceptionTranslator();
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
        try (Connection connection = openConnection()) {
            return runOn(connection, work);
        } catch (SQLException closeFailure) {
            throw new TransactionException("Transaction completed but failed to close its connection", closeFailure);
        }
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
            throw new TransactionException("Failed to commit transaction; outcome may be uncertain", e);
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

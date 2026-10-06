package com.observe.shared.persistence;

import com.observe.shared.persistence.sqlite.SqliteDataSource;
import com.observe.shared.persistence.sqlite.statement.RepositoryException;
import lombok.extern.slf4j.Slf4j;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.Objects;

@Slf4j
public final class TransactionManager {

    private final SqliteDataSource dataSource;

    public TransactionManager(SqliteDataSource dataSource) {
        this.dataSource = Objects.requireNonNull(dataSource, "dataSource");
    }

    public <T, E extends Exception> T execute(TransactionCallback<T, E> callback) throws E {
        Objects.requireNonNull(callback, "callback");

        final Connection connection;
        try {
            connection = dataSource.openConnection();
        } catch (SQLException e) {
            throw new RepositoryException("Failed to open connection for transaction", e);
        }

        try {
            return executeInTransaction(connection, callback);
        } finally {
            closeQuietly(connection);
        }
    }

    private <T, E extends Exception> T executeInTransaction(
        Connection connection, TransactionCallback<T, E> callback) throws E {

        final boolean originalAutoCommit;
        try {
            originalAutoCommit = connection.getAutoCommit();
            connection.setAutoCommit(false);
            log.trace("Transaction started (autoCommit restored to {} on exit)", originalAutoCommit);
        } catch (SQLException e) {
            throw new RepositoryException("Failed to configure transaction", e);
        }

        try {
            T result = callback.execute(connection);
            connection.commit();
            log.trace("Transaction committed");
            return result;
        } catch (Throwable failure) {
            log.debug("Transaction failed, rolling back: {}", failure.toString());
            rollback(connection, failure);
            throw rethrow(failure);
        } finally {
            restoreAutoCommit(connection, originalAutoCommit);
        }
    }

    private static void rollback(Connection connection, Throwable failure) {
        try {
            connection.rollback();
            log.trace("Rollback succeeded");
        } catch (Throwable rollbackError) {
            log.error("Rollback failed; original failure will be rethrown with this suppressed",
                rollbackError);
            failure.addSuppressed(rollbackError);
        }
    }

    private static void restoreAutoCommit(Connection connection, boolean originalAutoCommit) {
        try {
            connection.setAutoCommit(originalAutoCommit);
        } catch (SQLException e) {
            log.warn("Failed to restore autoCommit={} before closing; "
                    + "harmless for non-pooled connections, but a leak risk with connection pooling",
                originalAutoCommit, e);
        }
    }

    private static void closeQuietly(Connection connection) {
        try {
            connection.close();
        } catch (SQLException e) {
            log.warn("Failed to close connection after transaction", e);
        }
    }

    @SuppressWarnings({"unchecked", "TypeParameterUnusedInFormals"})
    private static <E extends Exception> E rethrow(Throwable failure) throws E {
        throw (E) failure;
    }

    @FunctionalInterface
    public interface TransactionCallback<T, E extends Exception> {
        T execute(Connection connection) throws E;
    }
}
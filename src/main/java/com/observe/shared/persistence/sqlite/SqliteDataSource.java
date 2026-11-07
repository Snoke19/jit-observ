package com.observe.shared.persistence.sqlite;

import com.observe.shared.persistence.PersistenceExceptionTranslator;
import com.observe.shared.persistence.jdbc.ConnectionCloseException;
import com.observe.shared.persistence.jdbc.ConnectionProvider;
import lombok.extern.slf4j.Slf4j;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Objects;
import java.util.Properties;
import java.util.function.Function;

@Slf4j
public final class SqliteDataSource implements ConnectionProvider {

    private static final int BUSY_TIMEOUT_MILLIS = 5_000;
    private static final String TRANSACTION_MODE_PROPERTY = "transaction_mode";

    private final Path databasePath;
    private final String jdbcUrl;
    private final PersistenceExceptionTranslator exceptionTranslator = new SqliteExceptionTranslator();

    public SqliteDataSource(Path databasePath) {
        this.databasePath = Objects.requireNonNull(databasePath)
            .toAbsolutePath()
            .normalize();
        this.jdbcUrl = "jdbc:sqlite:" + this.databasePath;
    }

    public void initialize() throws SQLException {
        try {
            Path parent = databasePath.getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }

            try (Connection connection = DriverManager.getConnection(jdbcUrl); Statement statement = connection.createStatement()) {
                statement.execute("PRAGMA journal_mode = WAL");
            }

            log.info("SQLite database initialized: {}", databasePath);

        } catch (IOException | SQLException e) {
            throw new SQLException("Failed to initialize SQLite database: " + databasePath, e);
        }
    }

    /**
     * Runs {@code work} on a new connection that is closed afterwards.
     */
    @Override
    public <T> T withConnection(Function<Connection, T> work) throws SQLException {
        Objects.requireNonNull(work, "work");
        Connection connection = openConnection();
        try (connection) {
            return work.apply(connection);
        } catch (SQLException closeFailure) {
            throw new ConnectionCloseException("Failed to close SQLite connection", closeFailure);
        }
    }

    @Override
    public PersistenceExceptionTranslator exceptionTranslator() {
        return exceptionTranslator;
    }

    public Connection openConnection() throws SQLException {
        long startNanos = System.nanoTime();
        Connection connection = DriverManager.getConnection(jdbcUrl, connectionProperties());
        try {
            configureConnection(connection);
            log.debug("SQLite connection acquired in {} μs", (System.nanoTime() - startNanos) / 1_000);
            return connection;
        } catch (SQLException e) {
            log.error("SQLite connection configuration failed", e);
            try {
                connection.close();
            } catch (SQLException closeError) {
                e.addSuppressed(closeError);
            }
            throw e;
        }
    }

    private static Properties connectionProperties() {
        Properties properties = new Properties();
        properties.setProperty(TRANSACTION_MODE_PROPERTY, "IMMEDIATE");
        return properties;
    }

    private static void configureConnection(Connection connection) throws SQLException {
        try (Statement statement = connection.createStatement()) {
            statement.execute("PRAGMA foreign_keys = ON");
            statement.execute("PRAGMA busy_timeout = " + BUSY_TIMEOUT_MILLIS);
            statement.execute("PRAGMA synchronous = NORMAL");
        }
    }
}

package com.observe.shared.persistence.sqlite;

import lombok.extern.slf4j.Slf4j;

import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Objects;

@Slf4j
public final class SqliteDataSource {

    private static final int BUSY_TIMEOUT_MILLIS = 5_000;

    private final Path databasePath;
    private final String jdbcUrl;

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

        } catch (Exception e) {
            throw new SQLException("Failed to initialize SQLite database: " + databasePath, e);
        }
    }

    public Connection openConnection() throws SQLException {
        long startNanos = System.nanoTime();
        Connection connection = DriverManager.getConnection(jdbcUrl);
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

    private static void configureConnection(Connection connection) throws SQLException {
        try (Statement statement = connection.createStatement()) {
            statement.execute("PRAGMA foreign_keys = ON");
            statement.execute("PRAGMA busy_timeout = " + BUSY_TIMEOUT_MILLIS);
            statement.execute("PRAGMA synchronous = NORMAL");
        }
    }
}

package com.observe.persistence.sqlite;

import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Objects;

/**
 * Small, unpooled SQLite connection factory. Each operation owns and closes its
 * connection; SQLite is the only datasource used by the application.
 */
public final class SqliteDataSource {

    private static final int BUSY_TIMEOUT_MILLIS = 5_000;

    private final Path databasePath;
    private final String jdbcUrl;

    public SqliteDataSource(Path databasePath) {
        this.databasePath = Objects.requireNonNull(databasePath, "databasePath")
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
        } catch (Exception e) {
            throw new SQLException("Unable to create SQLite database directory: " + databasePath, e);
        }
    }

    public Connection openConnection() throws SQLException {
        Connection connection = DriverManager.getConnection(jdbcUrl);

        try {
            configureConnection(connection);
            return connection;
        } catch (SQLException e) {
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
            statement.execute("PRAGMA journal_mode = WAL");
            statement.execute("PRAGMA synchronous = NORMAL");
        }
    }
}

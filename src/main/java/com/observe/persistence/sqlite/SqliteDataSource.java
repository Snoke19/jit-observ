package com.observe.persistence.sqlite;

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
        this.databasePath = Objects.requireNonNull(databasePath, "databasePath")
            .toAbsolutePath()
            .normalize();

        this.jdbcUrl = "jdbc:sqlite:" + this.databasePath;

        log.debug("Created SQLite data source: databasePath={}, jdbcUrl={}", this.databasePath, this.jdbcUrl);
    }

    public void initialize() throws SQLException {
        log.debug("Initializing SQLite data source...");
        log.debug("Database path: {}", databasePath);
        log.debug("Database exists before initialization: {}", Files.exists(databasePath));

        try {
            Path parent = databasePath.getParent();

            if (parent != null) {
                log.debug("Ensuring database directory exists: {}", parent);
                Files.createDirectories(parent);
            }

            log.debug("SQLite data source initialized: databasePath={}, exists={}", databasePath, Files.exists(databasePath));
        } catch (Exception e) {

            log.error("Failed to initialize SQLite data source: databasePath={}", databasePath, e);
            throw new SQLException("Unable to create SQLite database directory: " + databasePath, e);
        }
    }

    public Connection openConnection() throws SQLException {
        log.debug("Opening SQLite connection: jdbcUrl={}, databasePath={}", jdbcUrl, databasePath);

        long startNanos = System.nanoTime();
        Connection connection = DriverManager.getConnection(jdbcUrl);
        long elapsedMicros = (System.nanoTime() - startNanos) / 1_000;

        log.debug("SQLite connection opened: connection={}, elapsed={} μs, autoCommit={}, readOnly={}, closed={}",
            connection, elapsedMicros, connection.getAutoCommit(), connection.isReadOnly(), connection.isClosed()
        );

        try {
            configureConnection(connection);

            log.debug("SQLite connection configured successfully: connection={}, catalog={}, schema={}",
                connection, connection.getCatalog(), connection.getSchema()
            );

            return connection;
        } catch (SQLException e) {
            log.error("Failed to configure SQLite connection: connection={}, databasePath={}", connection, databasePath, e);

            try {
                log.debug("Closing SQLite connection after configuration failure: connection={}", connection);
                connection.close();
                log.debug("SQLite connection closed after configuration failure: connection={}", connection);
            } catch (SQLException closeError) {

                log.error("Failed to close SQLite connection after configuration failure: connection={}", connection, closeError);
                e.addSuppressed(closeError);
            }
            throw e;
        }
    }

    private static void configureConnection(Connection connection) throws SQLException {
        log.debug("Configuring SQLite connection: connection={}", connection);

        try (Statement statement = connection.createStatement()) {

            log.debug("Applying PRAGMA foreign_keys = ON");
            statement.execute("PRAGMA foreign_keys = ON");

            log.debug("Applying PRAGMA busy_timeout = {}", BUSY_TIMEOUT_MILLIS);
            statement.execute("PRAGMA busy_timeout = " + BUSY_TIMEOUT_MILLIS);

            log.debug("Applying PRAGMA journal_mode = WAL");
            statement.execute("PRAGMA journal_mode = WAL");

            log.debug("Applying PRAGMA synchronous = NORMAL");
            statement.execute("PRAGMA synchronous = NORMAL");
        }

        log.debug("SQLite connection configuration completed: connection={}", connection);
    }
}

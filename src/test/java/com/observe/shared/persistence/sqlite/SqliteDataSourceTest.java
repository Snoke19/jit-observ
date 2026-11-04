package com.observe.shared.persistence.sqlite;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.Statement;

import static org.assertj.core.api.Assertions.assertThat;

class SqliteDataSourceTest {

    @TempDir
    private Path tempDir;

    @Test
    void initialize_creates_the_database_and_enables_wal() throws Exception {
        SqliteDataSource dataSource = new SqliteDataSource(tempDir.resolve("nested/test.db"));

        dataSource.initialize();

        try (Connection connection = dataSource.openConnection();
             Statement statement = connection.createStatement()) {
            assertThat(pragma(statement, "journal_mode")).isEqualTo("wal");
        }
    }

    @Test
    void every_connection_gets_connection_scoped_pragmas() throws Exception {
        SqliteDataSource dataSource = new SqliteDataSource(tempDir.resolve("test.db"));
        dataSource.initialize();

        try (Connection connection = dataSource.openConnection();
             Statement statement = connection.createStatement()) {
            assertThat(pragma(statement, "foreign_keys")).isEqualTo("1");
            assertThat(pragma(statement, "busy_timeout")).isEqualTo("5000");
            assertThat(pragma(statement, "synchronous")).isEqualTo("1");
        }
    }

    private static String pragma(Statement statement, String name) throws Exception {
        try (ResultSet resultSet = statement.executeQuery("PRAGMA " + name)) {
            assertThat(resultSet.next()).isTrue();
            return resultSet.getString(1);
        }
    }
}

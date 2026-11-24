package com.observe.shared.persistence.sqlite;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.sql.*;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class LiquibaseMigratorTest {

    @TempDir
    private Path tempDir;

    @Test
    void migrate_does_not_close_the_caller_owned_connection() throws Exception {
        SqliteDataSource dataSource = new SqliteDataSource(tempDir.resolve("test.db"));

        try (Connection connection = dataSource.openConnection()) {
            LiquibaseMigrator.migrate(connection);

            assertThat(connection.isClosed()).isFalse();

            try (Statement statement = connection.createStatement();
                 ResultSet resultSet = statement.executeQuery("SELECT COUNT(*) FROM workspaces")) {
                assertThat(resultSet.next()).isTrue();
                assertThat(resultSet.getInt(1)).isZero();
            }
        }
    }

    @Test
    void migrate_is_idempotent_on_the_same_connection() throws Exception {
        SqliteDataSource dataSource = new SqliteDataSource(tempDir.resolve("test.db"));

        try (Connection connection = dataSource.openConnection()) {
            LiquibaseMigrator.migrate(connection);
            LiquibaseMigrator.migrate(connection);

            assertThat(connection.isClosed()).isFalse();
        }
    }

    private static void insertLegacySession(Connection connection, String id, String workspaceId, String createdAt)
        throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement("""
            INSERT INTO sessions (id, name, workspace_id, state, status, created_at, completed_at, loaded_at,
                                  report_path, report_size)
            VALUES (?, ?, ?, 'DONE', 'WARN', ?, NULL, ?, ?, 2048)
            """)) {
            statement.setString(1, id);
            statement.setString(2, "name-" + id);
            statement.setString(3, workspaceId);
            statement.setString(4, createdAt);
            statement.setString(5, createdAt);
            statement.setString(6, id + "/report.json");
            statement.executeUpdate();
        }
    }

    /**
     * Schema left behind by the previous implementation (schema.sql 001 plus changesets 002/003), before 004 and 005.
     * Legacy created_at is TEXT holding Instant.toString(). Liquibase history for 001-003 is not seeded: 001 is
     * IF NOT EXISTS, 002 creates the name index this shape omits, and 003 is guarded by preconditions, so the run
     * applies 004 and 005 to a legacy-shaped database.
     */
    private static void createLegacySchema(Connection connection) throws SQLException {
        execute(connection, """
            CREATE TABLE workspaces
            (
                id          TEXT PRIMARY KEY,
                name        TEXT NOT NULL,
                description TEXT,
                created_at  TEXT NOT NULL
            )
            """);
        execute(connection, """
            CREATE TABLE sessions
            (
                id           TEXT PRIMARY KEY,
                name         TEXT,
                workspace_id TEXT NOT NULL,
                state        TEXT NOT NULL,
                status       TEXT,
                created_at   TEXT NOT NULL,
                completed_at TEXT,
                loaded_at    TEXT,
                report_path  TEXT,
                report_size  INTEGER,
            
                FOREIGN KEY (workspace_id)
                    REFERENCES workspaces (id)
                    ON DELETE CASCADE
            )
            """);
    }

    private static void insertLegacyWorkspace(Connection connection, String id, String name) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
            "INSERT INTO workspaces (id, name, description, created_at) VALUES (?, ?, NULL, '2026-11-04T10:00:00Z')")) {
            statement.setString(1, id);
            statement.setString(2, name);
            statement.executeUpdate();
        }
    }

    @Test
    void migrate_halts_without_changes_when_legacy_created_at_is_not_a_valid_instant() throws Exception {
        SqliteDataSource dataSource = new SqliteDataSource(tempDir.resolve("legacy-invalid.db"));

        try (Connection connection = dataSource.openConnection()) {
            createLegacySchema(connection);
            insertLegacyWorkspace(connection, "ws-1", "demo");
            insertLegacySession(connection, "s-valid", "ws-1", "2026-11-04T20:27:01Z");
            insertLegacySession(connection, "s-invalid", "ws-1", "2026-02-30T00:00:00Z");

            assertThatThrownBy(() -> LiquibaseMigrator.migrate(connection)).isInstanceOf(SQLException.class);

            // The precondition halts before the table rebuild, so no session row is converted or lost.
            assertThat(sessionCount(connection)).isEqualTo(2);
            assertThat(createdAtStorageClass(connection, "s-valid")).isEqualTo("text");
            assertThat(legacyCreatedAt(connection, "s-invalid")).isEqualTo("2026-02-30T00:00:00Z");
        }
    }

    @Test
    void migrate_converts_legacy_iso_created_at_to_epoch_millis_and_keeps_session_data() throws Exception {
        SqliteDataSource dataSource = new SqliteDataSource(tempDir.resolve("legacy.db"));

        try (Connection connection = dataSource.openConnection()) {
            createLegacySchema(connection);
            insertLegacyWorkspace(connection, "ws-1", "demo");
            insertLegacySession(connection, "s-millis", "ws-1", "2026-11-04T20:27:01.123Z");
            insertLegacySession(connection, "s-seconds", "ws-1", "2026-11-04T20:27:01Z");
            insertLegacySession(connection, "s-nanos", "ws-1", "2026-11-04T20:27:01.123456789Z");
            insertLegacySession(connection, "s-pre-epoch", "ws-1", "1969-12-31T23:59:59.500Z");

            LiquibaseMigrator.migrate(connection);

            assertThat(sessionCount(connection)).isEqualTo(4);
            assertThat(createdAtStorageClass(connection, "s-millis")).isEqualTo("integer");
            assertThat(createdAtStorageClass(connection, "s-seconds")).isEqualTo("integer");
            assertThat(createdAtStorageClass(connection, "s-nanos")).isEqualTo("integer");
            assertThat(createdAtStorageClass(connection, "s-pre-epoch")).isEqualTo("integer");

            assertThat(createdAtEpochMillis(connection, "s-millis")).isEqualTo(1793824021123L);
            assertThat(createdAtEpochMillis(connection, "s-seconds")).isEqualTo(1793824021000L);
            // Sub-millisecond digits are truncated, as Instant.toEpochMilli() does when sessions are written.
            assertThat(createdAtEpochMillis(connection, "s-nanos")).isEqualTo(1793824021123L);
            assertThat(createdAtEpochMillis(connection, "s-pre-epoch")).isEqualTo(-500L);

            // The value must read back through the same mapping SessionRepository uses.
            assertThat(Instant.ofEpochMilli(createdAtEpochMillis(connection, "s-millis")))
                .isEqualTo(Instant.parse("2026-11-04T20:27:01.123Z"));

            try (PreparedStatement statement = connection.prepareStatement(
                "SELECT s.name, s.state, s.status, s.report_path, s.report_size, s.workspace_id, w.name AS workspace_name "
                    + "FROM sessions s JOIN workspaces w ON w.id = s.workspace_id WHERE s.id = ?")) {
                statement.setString(1, "s-millis");
                try (ResultSet rs = statement.executeQuery()) {
                    assertThat(rs.next()).isTrue();
                    assertThat(rs.getString("name")).isEqualTo("name-s-millis");
                    assertThat(rs.getString("state")).isEqualTo("DONE");
                    assertThat(rs.getString("status")).isEqualTo("WARN");
                    assertThat(rs.getString("report_path")).isEqualTo("s-millis/report.json");
                    assertThat(rs.getLong("report_size")).isEqualTo(2048L);
                    assertThat(rs.getString("workspace_id")).isEqualTo("ws-1");
                    assertThat(rs.getString("workspace_name")).isEqualTo("demo");
                }
            }

            try (Statement statement = connection.createStatement();
                 ResultSet rs = statement.executeQuery("PRAGMA foreign_key_list(sessions)")) {
                assertThat(rs.next()).isTrue();
                assertThat(rs.getString("table")).isEqualTo("workspaces");
                assertThat(rs.getString("from")).isEqualTo("workspace_id");
                assertThat(rs.getString("to")).isEqualTo("id");
                assertThat(rs.getString("on_delete")).isEqualTo("CASCADE");
                assertThat(rs.next()).isFalse();
            }

            try (Statement statement = connection.createStatement()) {
                statement.executeUpdate("DELETE FROM workspaces WHERE id = 'ws-1'");
            }
            assertThat(sessionCount(connection)).isZero();
        }
    }

    private static void execute(Connection connection, String sql) throws SQLException {
        try (Statement statement = connection.createStatement()) {
            statement.execute(sql);
        }
    }

    private static int sessionCount(Connection connection) throws SQLException {
        try (Statement statement = connection.createStatement();
             ResultSet rs = statement.executeQuery("SELECT COUNT(*) FROM sessions")) {
            assertThat(rs.next()).isTrue();
            return rs.getInt(1);
        }
    }

    private static String createdAtStorageClass(Connection connection, String id) throws SQLException {
        return queryString(connection, "SELECT typeof(created_at) FROM sessions WHERE id = ?", id);
    }

    private static String legacyCreatedAt(Connection connection, String id) throws SQLException {
        return queryString(connection, "SELECT created_at FROM sessions WHERE id = ?", id);
    }

    private static long createdAtEpochMillis(Connection connection, String id) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement("SELECT created_at FROM sessions WHERE id = ?")) {
            statement.setString(1, id);
            try (ResultSet rs = statement.executeQuery()) {
                assertThat(rs.next()).isTrue();
                return rs.getLong(1);
            }
        }
    }

    private static String queryString(Connection connection, String sql, String id) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, id);
            try (ResultSet rs = statement.executeQuery()) {
                assertThat(rs.next()).isTrue();
                return rs.getString(1);
            }
        }
    }
}

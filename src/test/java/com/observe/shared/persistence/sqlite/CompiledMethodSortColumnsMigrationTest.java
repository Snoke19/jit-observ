package com.observe.shared.persistence.sqlite;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;

import static org.assertj.core.api.Assertions.assertThat;

class CompiledMethodSortColumnsMigrationTest {

    private static final String MIGRATION_ID = "009-compiled-methods-sort-columns";

    @TempDir
    private Path tempDir;

    private static void insertMethod(Statement statement, String memberName, String compilations) throws SQLException {
        statement.execute("INSERT INTO compiled_methods "
            + "(session_id, method_id, member_name, created_at, compilations) "
            + "VALUES ('s1', '" + memberName + "', '" + memberName + "', 1, '" + compilations + "')");
    }

    private static void assertRow(Statement statement,
                                  String methodId,
                                  String compileId,
                                  String compiler,
                                  String level,
                                  Long iicount,
                                  int totalCompiles,
                                  Long nativeSize,
                                  Double queuedMillis,
                                  Double compileStartMillis,
                                  Double nmethodEmitMillis) throws SQLException {
        try (ResultSet rs = statement.executeQuery("""
            SELECT last_compile_id, last_compiler, last_level, last_iicount, total_compiles,
                   last_native_size, last_queued_millis, last_compile_start_millis, last_nmethod_emit_millis
            FROM compiled_methods WHERE method_id = '""" + methodId + "'")) {
            assertThat(rs.next()).isTrue();
            assertThat(rs.getString("last_compile_id")).isEqualTo(compileId);
            assertThat(rs.getString("last_compiler")).isEqualTo(compiler);
            assertThat(rs.getString("last_level")).isEqualTo(level);
            assertThat(nullableLong(rs, "last_iicount")).isEqualTo(iicount);
            assertThat(rs.getInt("total_compiles")).isEqualTo(totalCompiles);
            assertThat(nullableLong(rs, "last_native_size")).isEqualTo(nativeSize);
            assertThat(rs.getObject("last_queued_millis")).isEqualTo(queuedMillis);
            assertThat(rs.getObject("last_compile_start_millis")).isEqualTo(compileStartMillis);
            assertThat(rs.getObject("last_nmethod_emit_millis")).isEqualTo(nmethodEmitMillis);
        }
    }

    private static Long nullableLong(ResultSet rs, String column) throws SQLException {
        long value = rs.getLong(column);
        return rs.wasNull() ? null : value;
    }

    @Test
    void backfills_sort_columns_from_existing_compilations_json() throws SQLException {
        SqliteDataSource dataSource = new SqliteDataSource(tempDir.resolve("legacy.db"));

        try (Connection connection = dataSource.openConnection()) {
            LiquibaseMigrator.migrate(connection);
        }

        try (Connection connection = dataSource.openConnection(); Statement statement = connection.createStatement()) {
            for (String column : new String[]{
                "last_compile_id", "last_compiler", "last_level", "last_iicount", "total_compiles",
                "last_native_size", "last_queued_millis", "last_compile_start_millis", "last_nmethod_emit_millis"
            }) {
                statement.execute("ALTER TABLE compiled_methods DROP COLUMN " + column);
            }
            statement.execute("DELETE FROM DATABASECHANGELOG WHERE ID = '" + MIGRATION_ID + "'");
            statement.execute("INSERT INTO workspaces (id, name, created_at) VALUES ('w1', 'legacy', '2027-01-01')");
            statement.execute("INSERT INTO sessions (id, workspace_id, state, created_at) VALUES ('s1', 'w1', 'DONE', 1)");
            insertMethod(statement, "empty", "[]");
            insertMethod(statement, "queued_and_emitted", """
                [{"compileId":"1"},
                 {"compileId":"2","queued":{"stampMillis":10.0,"level":"LEVEL_1","iicount":100},
                  "task":{"stampMillis":20.0},"taskDone":{"nativeSize":300},
                  "nmethod":{"stampMillis":30.0,"compiler":"C2"}},
                 null]""");
            insertMethod(statement, "c1_without_level", """
                [{"compileId":"3","queued":{"stampMillis":11.0,"level":"LEVEL_2","iicount":50,"compiler":"C2"},
                  "nmethod":{"compiler":"C1"}}]""");
        }

        try (Connection connection = dataSource.openConnection()) {
            LiquibaseMigrator.migrate(connection);
        }

        try (Connection connection = dataSource.openConnection(); Statement statement = connection.createStatement()) {
            assertRow(statement, "empty", null, null, null, null, 0, null, null, null, null);
            assertRow(statement, "queued_and_emitted", "2", "C2", "LEVEL_4", 100L, 3, 300L, 10.0, 20.0, 30.0);
            assertRow(statement, "c1_without_level", "3", "C1", null, 50L, 1, null, 11.0, null, null);
        }
    }
}

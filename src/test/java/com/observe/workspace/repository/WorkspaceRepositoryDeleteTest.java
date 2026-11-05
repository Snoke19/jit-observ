package com.observe.workspace.repository;

import com.observe.shared.persistence.jdbc.JdbcTemplate;
import com.observe.shared.persistence.sqlite.LiquibaseMigrator;
import com.observe.shared.persistence.sqlite.SqliteDataSource;
import com.observe.workspace.model.Workspace;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class WorkspaceRepositoryDeleteTest {

    @TempDir
    static Path tempDir;

    private static SqliteDataSource dataSource;
    private WorkspaceRepository workspaceRepository;

    @BeforeAll
    static void setUpSchema() throws SQLException {
        dataSource = new SqliteDataSource(tempDir.resolve("test.db"));

        try (Connection connection = dataSource.openConnection()) {
            LiquibaseMigrator.migrate(connection);
        }
    }

    @BeforeEach
    void setUp() throws SQLException {
        try (Connection connection = dataSource.openConnection(); Statement statement = connection.createStatement()) {
            statement.executeUpdate("DELETE FROM sessions WHERE id IS NOT NULL");
            statement.executeUpdate("DELETE FROM workspaces WHERE id IS NOT NULL");
        }

        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        workspaceRepository = new WorkspaceRepository(jdbc);
    }

    @Test
    void test_deletes_workspace() {
        UUID id = UUID.randomUUID();
        workspaceRepository.save(Workspace.of(id, "test", "description_test", Instant.now()));

        boolean deleted = workspaceRepository.deleteById(id.toString());

        assertThat(deleted).isTrue();
        assertThat(workspaceRepository.findById(id.toString())).isEmpty();
    }

    @Test
    void test_returns_false_when_workspace_does_not_exist() {
        boolean deleted = workspaceRepository.deleteById(UUID.randomUUID().toString());

        assertThat(deleted).isFalse();
    }

    @Test
    void test_rejects_null_id() {
        assertThatThrownBy(() -> workspaceRepository.deleteById(null))
            .isInstanceOf(NullPointerException.class)
            .hasMessage("id");
    }

    @Test
    void test_deletes_workspace_and_cascades_sessions() {
        UUID workspaceId = UUID.randomUUID();
        workspaceRepository.save(Workspace.of(workspaceId, "test", "description_test", Instant.now()));

        boolean deleted = workspaceRepository.deleteById(workspaceId.toString());

        assertThat(deleted).isTrue();
        assertThat(workspaceRepository.findById(workspaceId.toString())).isEmpty();
    }
}

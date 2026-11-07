package com.observe.workspace.repository;

import com.observe.domain.workspace.model.Workspace;
import com.observe.domain.workspace.repository.WorkspaceRepository;
import com.observe.shared.persistence.jdbc.JdbcTemplate;
import com.observe.shared.persistence.sqlite.LiquibaseMigrator;
import com.observe.shared.persistence.sqlite.SqliteDataSource;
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

class WorkspaceRepositoryExistTest {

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
            statement.executeUpdate("DELETE FROM sessions");
            statement.executeUpdate("DELETE FROM workspaces");
        }

        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        workspaceRepository = new WorkspaceRepository(jdbc);
    }

    @Test
    void exists_reports_only_stored_workspaces() {
        UUID id = UUID.randomUUID();
        Instant now = Instant.now();
        Workspace saved = workspaceRepository.save(Workspace.of(id, "exists", "d", now));

        assertThat(workspaceRepository.exists(saved.id().toString())).isTrue();
        assertThat(workspaceRepository.exists(UUID.randomUUID().toString())).isFalse();
        assertThat(workspaceRepository.exists("not-a-uuid")).isFalse();
    }

    @Test
    void rejects_null_id() {
        assertThatThrownBy(() -> workspaceRepository.exists(null))
            .isInstanceOf(NullPointerException.class)
            .hasMessage("id");
    }
}

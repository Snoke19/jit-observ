package com.observe.workspace.repository;

import com.observe.domain.session.model.Session;
import com.observe.domain.session.repository.SessionRepository;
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

class WorkspaceRepositoryDeleteTest {

    @TempDir
    static Path tempDir;

    private static SqliteDataSource dataSource;
    private WorkspaceRepository workspaceRepository;
    private SessionRepository sessionRepository;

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
        sessionRepository = new SessionRepository(jdbc);
    }

    @Test
    void deletes_workspace() {
        UUID id = UUID.randomUUID();
        workspaceRepository.save(Workspace.of(id, "test", "description_test", Instant.now()));

        boolean deleted = workspaceRepository.deleteById(id.toString());

        assertThat(deleted).isTrue();
        assertThat(workspaceRepository.findById(id.toString())).isEmpty();
    }

    @Test
    void returns_false_when_workspace_does_not_exist() {
        boolean deleted = workspaceRepository.deleteById(UUID.randomUUID().toString());

        assertThat(deleted).isFalse();
    }

    @Test
    void rejects_null_id() {
        assertThatThrownBy(() -> workspaceRepository.deleteById(null))
            .isInstanceOf(NullPointerException.class)
            .hasMessage("id");
    }

    @Test
    void deletes_workspace_and_cascades_sessions() {
        UUID workspaceId = UUID.randomUUID();
        Workspace workspace = workspaceRepository.save(Workspace.of(workspaceId, "test", "description_test", Instant.now()));
        saveSession(workspace.id().toString(), Instant.now());
        saveSession(workspace.id().toString(), Instant.now());

        assertThat(sessionRepository.findAll()).hasSize(2);

        boolean result = workspaceRepository.deleteById(workspaceId.toString());

        assertThat(result).isTrue();
        assertThat(workspaceRepository.findById(workspaceId.toString())).isEmpty();
        assertThat(sessionRepository.findAll()).isEmpty();
    }

    @Test
    void deletes_workspace_without_sessions() {
        UUID workspaceId = UUID.randomUUID();
        workspaceRepository.save(Workspace.of(workspaceId, "test", "description_test", Instant.now()));

        assertThat(workspaceRepository.deleteById(workspaceId.toString())).isTrue();
        assertThat(workspaceRepository.findById(workspaceId.toString())).isEmpty();
    }

    private void saveSession(String workspaceId, Instant createdAt) {
        Session session = Session.builder()
            .id(UUID.randomUUID())
            .name("session")
            .workspaceId(workspaceId)
            .state(Session.State.PENDING)
            .createdAt(createdAt)
            .build();

        sessionRepository.save(session, workspaceId).orElseThrow();
    }
}

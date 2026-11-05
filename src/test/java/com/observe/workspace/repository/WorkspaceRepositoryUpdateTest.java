package com.observe.workspace.repository;

import com.observe.session.model.Session;
import com.observe.session.repository.SessionRepository;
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
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class WorkspaceRepositoryUpdateTest {

    @TempDir
    static Path tempDir;

    private static SqliteDataSource dataSource;
    private SessionRepository sessionRepository;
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
        sessionRepository = new SessionRepository(jdbc);
    }

    @Test
    void test_updates_workspace() {
        UUID id = UUID.randomUUID();
        Instant now = Instant.now();
        Workspace original = workspaceRepository.save(Workspace.of(id, "original", "original_description", now));

        Workspace updated = Workspace.of(id, "updated", "updated_description", now);
        Optional<Workspace> result = workspaceRepository.update(updated);

        assertThat(result).isPresent();
        assertThat(result.get().id()).isEqualTo(original.id());
        assertThat(result.get().name()).isEqualTo("updated");
        assertThat(result.get().description()).isEqualTo("updated_description");
        assertThat(result.get().createdAt()).isEqualTo(now);
        assertThat(result.get().sessions()).isEmpty();
    }

    @Test
    void test_returns_empty_when_workspace_does_not_exist() {
        Workspace workspace = Workspace.of(UUID.randomUUID(), "updated", "updated_description", Instant.now());

        Optional<Workspace> result = workspaceRepository.update(workspace);

        assertThat(result).isEmpty();
    }

    @Test
    void test_rejects_null_workspace() {
        assertThatThrownBy(() -> workspaceRepository.update(null))
            .isInstanceOf(NullPointerException.class)
            .hasMessage("workspace cannot be null");
    }

    @Test
    void test_rejects_workspace_with_null_id() {
        Workspace workspace = Workspace.of(
            null, "test", "description_test", Instant.now()
        );

        assertThatThrownBy(() -> workspaceRepository.update(workspace))
            .isInstanceOf(NullPointerException.class)
            .hasMessage("id");
    }

    @Test
    void rejects_null_name() {
        Workspace workspace = Workspace.of(UUID.randomUUID(), null, "description_test", Instant.now());

        assertThatThrownBy(() -> workspaceRepository.update(workspace))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessage("name cannot be empty or null");
    }

    @Test
    void test_updates_workspace_with_null_description() {
        UUID id = UUID.randomUUID();
        Instant now = Instant.now();

        workspaceRepository.save(Workspace.of(id, "original", "original_description", now));

        Workspace updated = Workspace.of(id, "updated", null, now);
        Optional<Workspace> result = workspaceRepository.update(updated);

        assertThat(result).isPresent();
        assertThat(result.get().name()).isEqualTo("updated");
        assertThat(result.get().description()).isNull();
    }

    @Test
    void rejects_empty_name() {
        Workspace workspace = Workspace.of(UUID.randomUUID(), "", "description", Instant.now());

        assertThatThrownBy(() -> workspaceRepository.update(workspace))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessage("name cannot be empty or null");
    }

    @Test
    void rejects_blank_name() {
        Workspace workspace = Workspace.of(UUID.randomUUID(), "   ", "description", Instant.now());

        assertThatThrownBy(() -> workspaceRepository.update(workspace))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessage("name cannot be empty or null");
    }

    @Test
    void update_preserves_existing_sessions() {
        UUID id = UUID.randomUUID();
        Instant now = Instant.now();

        Workspace workspace = Workspace.of(id, "original", "description", now);
        workspaceRepository.save(workspace);

        UUID firstSessionId = saveSession(id.toString(), now);
        UUID secondSessionId = saveSession(id.toString(), now.plusSeconds(1));

        Workspace updated = Workspace.of(id, "Updated name", "Updated description", now);

        Optional<Workspace> result = workspaceRepository.update(updated);
        assertThat(result).isPresent();

        Workspace actual = result.orElseThrow();

        assertThat(workspaceRepository.findAll()).hasSize(1);
        assertThat(actual.name()).isEqualTo("Updated name");
        assertThat(actual.description()).isEqualTo("Updated description");
        assertThat(actual.sessions())
            .extracting(Workspace.SessionInfo::id)
            .containsExactly(secondSessionId, firstSessionId);
    }

    private UUID saveSession(String workspaceId, Instant createdAt) {
        Session session = Session.builder()
            .id(UUID.randomUUID())
            .name("session")
            .workspaceId(workspaceId)
            .state(Session.State.PENDING)
            .createdAt(createdAt)
            .build();

        sessionRepository.save(session, workspaceId).orElseThrow();
        return session.getId();
    }
}

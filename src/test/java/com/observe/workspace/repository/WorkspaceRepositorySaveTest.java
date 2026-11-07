package com.observe.workspace.repository;

import com.observe.domain.workspace.model.Workspace;
import com.observe.domain.workspace.repository.WorkspaceRepository;
import com.observe.shared.persistence.PersistenceConstraintViolationException;
import com.observe.shared.persistence.PersistenceUnexpectedResultException;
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
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

public class WorkspaceRepositorySaveTest {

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
    void test_save_workspace() {
        UUID id = UUID.randomUUID();
        Instant now = Instant.now();
        Workspace saved = workspaceRepository.save(Workspace.of(id, "test", "description_test", now));

        assertThat(saved).isNotNull();
        assertThat(saved.id()).isEqualTo(id);
        assertThat(saved.name()).isEqualTo("test");
        assertThat(saved.description()).isEqualTo("description_test");
        assertThat(saved.createdAt()).isEqualTo(now);
    }

    @Test
    void test_save_workspace_and_load_back() {
        UUID id = UUID.randomUUID();
        Instant now = Instant.now();
        Workspace saved = workspaceRepository.save(Workspace.of(id, "test", "description_test", now));

        Optional<Workspace> loaded = workspaceRepository.findById(saved.id().toString());

        assertThat(loaded.isPresent()).isTrue();
        assertThat(loaded.get().id()).isEqualTo(id);
        assertThat(loaded.get().name()).isEqualTo(saved.name());
        assertThat(loaded.get().description()).isEqualTo(saved.description());
        assertThat(loaded.get().createdAt()).isInstanceOf(Instant.class).isEqualTo(now);
        assertThat(workspaceRepository.findSessionIdsByWorkspaceId(id.toString())).isEmpty();
    }

    @Test
    void test_throws_on_duplicate_id() {
        UUID id = UUID.randomUUID();
        Instant now = Instant.now();
        Workspace workspace1 = Workspace.of(id, "test", "test_description", now);
        workspaceRepository.save(workspace1);

        Workspace workspace2 = Workspace.of(id, "test", "test_description", now);

        assertThatThrownBy(() -> workspaceRepository.save(workspace2))
            .isInstanceOf(PersistenceConstraintViolationException.class)
            .satisfies(e -> assertThat(((PersistenceConstraintViolationException) e).getType())
                .isEqualTo(PersistenceConstraintViolationException.Type.UNIQUE))
            .hasCauseInstanceOf(SQLException.class);
    }

    @Test
    void test_save_throws_unexpected_result_when_affected_not_one() {
        JdbcTemplate mockJdbc = mock(JdbcTemplate.class);
        when(mockJdbc.update(any(), any())).thenReturn(0);
        WorkspaceRepository repo = new WorkspaceRepository(mockJdbc);

        Workspace workspace = Workspace.of(UUID.randomUUID(), "test", "desc", Instant.now());
        assertThatThrownBy(() -> repo.save(workspace))
            .isInstanceOf(PersistenceUnexpectedResultException.class)
            .hasMessageContaining("Expected to insert one workspace, but inserted 0");
    }

    @Test
    void test_rejects_null_workspace() {
        assertThatThrownBy(() -> workspaceRepository.save(null))
            .isInstanceOf(NullPointerException.class)
            .hasMessageContaining("workspace cannot be null");
    }

    @Test
    void test_save_workspace_with_name_is_null() {
        UUID id = UUID.randomUUID();
        Instant now = Instant.now();
        Workspace workspace = Workspace.of(id, null, "description_test", now);

        assertThatThrownBy(() -> workspaceRepository.save(workspace))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessage("name cannot be empty or null");
    }

    @Test
    void test_save_workspace_with_createdAt_is_null() {
        UUID id = UUID.randomUUID();
        Workspace workspace = Workspace.of(id, "test", "description_test", null);

        assertThatThrownBy(() -> workspaceRepository.save(workspace))
            .isInstanceOf(NullPointerException.class)
            .hasMessageContaining("createdAt cannot be null");
    }

    @Test
    void test_save_workspace_with_id_is_null() {
        Instant now = Instant.now();
        Workspace workspace = Workspace.of(null, "test", "description_test", now);

        assertThatThrownBy(() -> workspaceRepository.save(workspace))
            .isInstanceOf(NullPointerException.class)
            .hasMessageContaining("id cannot be null");
    }

    @Test
    void rejects_empty_name() {
        Workspace workspace = Workspace.of(UUID.randomUUID(), "", "description", Instant.now());

        assertThatThrownBy(() -> workspaceRepository.save(workspace))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessage("name cannot be empty or null");
    }

    @Test
    void rejects_blank_name() {
        Workspace workspace = Workspace.of(UUID.randomUUID(), "   ", "description", Instant.now());

        assertThatThrownBy(() -> workspaceRepository.save(workspace))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessage("name cannot be empty or null");
    }
}

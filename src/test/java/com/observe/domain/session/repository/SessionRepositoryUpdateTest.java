package com.observe.domain.session.repository;

import com.observe.domain.session.model.Session;
import com.observe.domain.workspace.model.Workspace;
import com.observe.domain.workspace.repository.WorkspaceRepository;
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
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

public class SessionRepositoryUpdateTest {

    @TempDir
    static Path tempDir;

    private static SqliteDataSource dataSource;
    private SessionRepository sessionRepository;
    private String workspaceId;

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
        sessionRepository = new SessionRepository(jdbc);

        UUID id = UUID.randomUUID();
        Instant now = Instant.now();
        Workspace workspace = new WorkspaceRepository(jdbc).save(Workspace.of(id, "test-workspace", "desc", now));
        workspaceId = workspace.id().toString();
    }

    private Session newPendingSession() {
        return Session.builder()
            .id(UUID.randomUUID())
            .name("test-session")
            .createdAt(Instant.now())
            .state(Session.State.PENDING)
            .build();
    }

    @Test
    void test_rejects_null_session_id() {
        Session session = Session.builder()
            .state(Session.State.PENDING)
            .build();

        assertThatThrownBy(() -> sessionRepository.update(session))
            .isInstanceOf(NullPointerException.class)
            .hasMessageContaining("session.id");
    }

    @Test
    void test_rejects_null_state() {
        Session session = Session.builder()
            .id(UUID.randomUUID())
            .state(null)
            .build();

        assertThatThrownBy(() -> sessionRepository.update(session))
            .isInstanceOf(NullPointerException.class)
            .hasMessageContaining("session.state");
    }

    @Test
    void test_returned_session_does_not_inject_workspace_id() {
        Session pending = newPendingSession();
        sessionRepository.save(pending, workspaceId);

        Session returned = sessionRepository.update(Session.builder()
            .id(UUID.fromString(pending.getId().toString()))
            .name(pending.getName())
            .createdAt(pending.getCreatedAt())
            .state(Session.State.RUNNING)
            .build()).orElseThrow();

        assertThat(returned.getWorkspaceId()).isNull();
    }

    @Test
    void test_persists_name_update() {
        Session pending = Session.builder()
            .id(UUID.randomUUID())
            .name("original")
            .createdAt(Instant.now())
            .state(Session.State.PENDING)
            .build();
        sessionRepository.save(pending, workspaceId);

        sessionRepository.update(Session.builder()
            .id(UUID.fromString(pending.getId().toString()))
            .name("updated")
            .createdAt(pending.getCreatedAt())
            .state(Session.State.RUNNING)
            .build());

        assertThat(sessionRepository.findByIdAndWorkspaceId(pending.getId().toString(), workspaceId).orElseThrow().getName())
            .isEqualTo("updated");
    }

    @Test
    void test_persists_report_size_update() {
        Session pending = newPendingSession();
        sessionRepository.save(pending, workspaceId);

        sessionRepository.update(Session.builder()
            .id(UUID.fromString(pending.getId().toString()))
            .name(pending.getName())
            .createdAt(pending.getCreatedAt())
            .state(Session.State.DONE)
            .reportFileSize(2048L)
            .build());

        Session reloaded = sessionRepository.findByIdAndWorkspaceId(pending.getId().toString(), workspaceId).orElseThrow();
        assertThat(reloaded.getReportFileSize()).isEqualTo(2048L);
    }

    @Test
    void test_persists_report_size_zero_update() {
        Session pending = newPendingSession();
        sessionRepository.save(pending, workspaceId);

        sessionRepository.update(Session.builder()
            .id(UUID.fromString(pending.getId().toString()))
            .name(pending.getName())
            .createdAt(pending.getCreatedAt())
            .state(Session.State.DONE)
            .reportFileSize(0L)
            .build());

        assertThat(sessionRepository.findByIdAndWorkspaceId(pending.getId().toString(), workspaceId).orElseThrow().getReportFileSize())
            .isEqualTo(0L);
    }

    @Test
    void test_persists_class_locations_update() {
        Session pending = newPendingSession();
        sessionRepository.save(pending, workspaceId);

        sessionRepository.update(Session.builder()
            .id(UUID.fromString(pending.getId().toString()))
            .name(pending.getName())
            .createdAt(pending.getCreatedAt())
            .state(Session.State.DONE)
            .classLocations(List.of("/classes", "/lib/deps.jar"))
            .build());

        Session reloaded = sessionRepository.findByIdAndWorkspaceId(pending.getId().toString(), workspaceId).orElseThrow();
        assertThat(reloaded.getClassLocations()).containsExactly("/classes", "/lib/deps.jar");
    }

    @Test
    void test_persists_status() {
        Session pending = newPendingSession();
        sessionRepository.save(pending, workspaceId);

        sessionRepository.update(Session.builder()
            .id(UUID.fromString(pending.getId().toString()))
            .name(pending.getName())
            .createdAt(pending.getCreatedAt())
            .state(Session.State.DONE)
            .status(Session.Status.WARN)
            .build());

        assertThat(sessionRepository.findByIdAndWorkspaceId(pending.getId().toString(), workspaceId).orElseThrow().getStatus())
            .isEqualTo(Session.Status.WARN);
    }

    @Test
    void test_clears_status_when_set_to_null() {
        Session pending = newPendingSession();
        sessionRepository.save(pending, workspaceId);

        sessionRepository.update(Session.builder()
            .id(UUID.fromString(pending.getId().toString()))
            .name(pending.getName())
            .createdAt(pending.getCreatedAt())
            .state(Session.State.DONE)
            .status(Session.Status.OK)
            .build());

        sessionRepository.update(Session.builder()
            .id(UUID.fromString(pending.getId().toString()))
            .name(pending.getName())
            .createdAt(pending.getCreatedAt())
            .state(Session.State.RUNNING)
            .status(null)
            .build());

        assertThat(sessionRepository.findByIdAndWorkspaceId(pending.getId().toString(), workspaceId).orElseThrow().getStatus()).isNull();
    }

    @Test
    void test_returns_empty_for_unknown_id() {
        Session unknown = Session.builder()
            .id(UUID.randomUUID())
            .state(Session.State.PENDING)
            .build();

        Optional<Session> result = sessionRepository.update(unknown);
        assertThat(result).isEmpty();
    }

    @Test
    void test_update_throws_unexpected_result_when_affected_rows_greater_than_one() {
        JdbcTemplate mockJdbc = mock(JdbcTemplate.class);
        when(mockJdbc.update(any(), any())).thenReturn(2);
        SessionRepository repo = new SessionRepository(mockJdbc);

        Session session = Session.builder()
            .id(UUID.randomUUID())
            .state(Session.State.PENDING)
            .build();

        assertThatThrownBy(() -> repo.update(session))
            .isInstanceOf(PersistenceUnexpectedResultException.class)
            .hasMessageContaining("Expected to update at most 1 session row, but affected 2");
    }

    @Test
    void test_does_not_overwrite_immutable_fields() {
        Session pending = Session.builder()
            .id(UUID.randomUUID())
            .name("test-session")
            .createdAt(Instant.parse("2026-01-01T10:00:00Z"))
            .state(Session.State.PENDING)
            .build();
        sessionRepository.save(pending, workspaceId);

        String originalId = pending.getId().toString();

        Session mutated = Session.builder()
            .id(UUID.fromString(pending.getId().toString()))
            .name(pending.getName())
            .createdAt(pending.getCreatedAt())
            .state(Session.State.RUNNING)
            .build();
        sessionRepository.update(mutated);

        Session reloaded = sessionRepository.findByIdAndWorkspaceId(originalId, workspaceId).orElseThrow();
        assertThat(reloaded.getCreatedAt()).isEqualTo(pending.getCreatedAt());
        assertThat(reloaded.getWorkspaceId()).isEqualTo(workspaceId);
    }

    @Test
    void test_rejects_null_session() {
        assertThatThrownBy(() -> sessionRepository.update(null)).isInstanceOf(NullPointerException.class);
    }

    @Test
    void test_returned_session_preserves_input_fields() {
        Session pending = Session.builder()
            .id(UUID.randomUUID())
            .name("my-session")
            .createdAt(Instant.now())
            .state(Session.State.PENDING)
            .build();
        sessionRepository.save(pending, workspaceId);

        Session returned = sessionRepository.update(Session.builder()
            .id(UUID.fromString(pending.getId().toString()))
            .name(pending.getName())
            .createdAt(pending.getCreatedAt())
            .state(Session.State.DONE)
            .status(Session.Status.WARN)
            .reportFileSize(512L)
            .build()).orElseThrow();

        assertThat(returned.getId()).isEqualTo(pending.getId());
        assertThat(returned.getName()).isEqualTo("my-session");
        assertThat(returned.getState()).isEqualTo(Session.State.DONE);
        assertThat(returned.getStatus()).isEqualTo(Session.Status.WARN);
        assertThat(returned.getReportFileSize()).isEqualTo(512L);
        assertThat(returned.getWorkspaceId()).isNull();
    }
}

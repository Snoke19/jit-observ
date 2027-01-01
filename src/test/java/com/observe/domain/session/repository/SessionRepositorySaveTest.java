package com.observe.domain.session.repository;

import com.observe.domain.session.model.Session;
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
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import java.nio.file.Path;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

public class SessionRepositorySaveTest {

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
        Workspace workspace = new Workspace(id, "test-workspace", "desc", now);
        Workspace savedWorkspace = new WorkspaceRepository(jdbc).save(workspace);
        workspaceId = savedWorkspace.id().toString();
    }

    private Session.SessionBuilder newPendingSession() {
        return Session.builder()
            .id(UUID.randomUUID())
            .name("test-session")
            .createdAt(Instant.now())
            .state(Session.State.PENDING);
    }

    @Test
    void test_persists_session_with_pending_state() {
        Session session = newPendingSession().build();
        Session saved = sessionRepository.save(session, workspaceId);

        assertThat(saved.getId()).isEqualTo(session.getId());
        assertThat(saved.getState()).isEqualTo(Session.State.PENDING);
        assertThat(saved.getCreatedAt()).isEqualTo(session.getCreatedAt());
    }

    @Test
    void test_persisted_session_can_be_loaded_back() {
        Session session = newPendingSession().build();
        sessionRepository.save(session, workspaceId);

        Session loaded = sessionRepository.findByIdAndWorkspaceId(session.getId().toString(), workspaceId).orElseThrow();

        assertThat(loaded.getId()).isEqualTo(session.getId());
        assertThat(loaded.getState()).isEqualTo(Session.State.PENDING);
        assertThat(loaded.getCreatedAt()).isEqualTo(Instant.ofEpochMilli(session.getCreatedAt().toEpochMilli()));
    }

    @Test
    void test_throws_when_workspace_does_not_exist() {
        Session session = newPendingSession().build();
        assertThatThrownBy(() -> sessionRepository.save(session, UUID.randomUUID().toString()))
            .isInstanceOf(PersistenceConstraintViolationException.class)
            .satisfies(e -> assertThat(((PersistenceConstraintViolationException) e).getType())
                .isEqualTo(PersistenceConstraintViolationException.Type.FOREIGN_KEY));
    }

    @Test
    void test_throws_on_duplicate_id() {
        Session session = newPendingSession().build();
        sessionRepository.save(session, workspaceId);

        Session duplicate = Session.builder()
            .id(UUID.fromString(session.getId().toString()))
            .name("test-session")
            .createdAt(Instant.now())
            .state(Session.State.PENDING)
            .build();

        assertThatThrownBy(() -> sessionRepository.save(duplicate, workspaceId))
            .isInstanceOf(PersistenceConstraintViolationException.class)
            .satisfies(e -> assertThat(((PersistenceConstraintViolationException) e).getType())
                .isEqualTo(PersistenceConstraintViolationException.Type.UNIQUE));
    }

    @Test
    void test_save_throws_unexpected_result_when_affected_rows_not_one() {
        JdbcTemplate mockJdbc = mock(JdbcTemplate.class);
        when(mockJdbc.update(any(), any())).thenReturn(0);
        SessionRepository repo = new SessionRepository(mockJdbc);

        Session session = newPendingSession().build();
        assertThatThrownBy(() -> repo.save(session, workspaceId))
            .isInstanceOf(PersistenceUnexpectedResultException.class)
            .hasMessageContaining("Expected to insert 1 session row, but affected 0");
    }

    @Test
    void test_rejects_null_session() {
        assertThatThrownBy(() -> sessionRepository.save(null, workspaceId))
            .isInstanceOf(NullPointerException.class)
            .hasMessageContaining("session");
    }

    @Test
    void test_rejects_null_workspace_id() {
        Session session = newPendingSession().build();
        assertThatThrownBy(() -> sessionRepository.save(session, null))
            .isInstanceOf(NullPointerException.class)
            .hasMessageContaining("workspaceId");
    }

    @Test
    void test_rejects_null_state() {
        Session session = Session.builder()
            .id(UUID.randomUUID())
            .name("test-session")
            .state(null)
            .build();

        assertThatThrownBy(() -> sessionRepository.save(session, workspaceId))
            .isInstanceOf(NullPointerException.class)
            .hasMessageContaining("session.state");
    }

    @Test
    void test_rejects_null_created_at() {
        Session session = newPendingSession()
            .createdAt(null)
            .build();

        assertThatThrownBy(() -> sessionRepository.save(session, workspaceId))
            .isInstanceOf(NullPointerException.class)
            .hasMessageContaining("session.createdAt");
    }

    @Test
    void test_persists_created_at() {
        Instant createdAt = Instant.parse("2026-01-01T10:00:00Z");
        Session session = newPendingSession()
            .createdAt(createdAt)
            .build();

        sessionRepository.save(session, workspaceId);
        Session loaded = sessionRepository.findByIdAndWorkspaceId(session.getId().toString(), workspaceId).orElseThrow();

        assertThat(loaded.getCreatedAt()).isEqualTo(createdAt);
    }

    @Test
    void test_persists_optional_fields() {
        Session session = newPendingSession()
            .status(Session.Status.WARN)
            .reportFileSize(1024L)
            .build();

        sessionRepository.save(session, workspaceId);
        Session loaded = sessionRepository.findByIdAndWorkspaceId(session.getId().toString(), workspaceId).orElseThrow();

        assertThat(loaded.getStatus()).isEqualTo(Session.Status.WARN);
        assertThat(loaded.getReportFileSize()).isEqualTo(1024L);
    }

    @Test
    void test_rejects_null_session_id() {
        Session session = Session.builder()
            .name("test-session")
            .state(Session.State.PENDING)
            .build();

        assertThatThrownBy(() -> sessionRepository.save(session, workspaceId))
            .isInstanceOf(NullPointerException.class)
            .hasMessageContaining("session.id");
    }

    @Test
    void test_persists_session_with_null_optional_fields() {
        Session session = newPendingSession()
            .status(null)
            .reportFileSize(null)
            .build();

        sessionRepository.save(session, workspaceId);

        Session loaded = sessionRepository.findByIdAndWorkspaceId(session.getId().toString(), workspaceId).orElseThrow();

        assertThat(loaded.getStatus()).isNull();
        assertThat(loaded.getReportFileSize()).isNull();
    }

    @Test
    void test_persists_null_name() {
        Session session = newPendingSession().name(null).build();

        assertThatThrownBy(() -> sessionRepository.save(session, workspaceId))
            .isInstanceOf(NullPointerException.class)
            .hasMessageContaining("session.name");
    }

    @Test
    void test_persists_non_null_name() {
        Session session = newPendingSession().name("smoke-test").build();
        sessionRepository.save(session, workspaceId);

        Session loaded = sessionRepository.findByIdAndWorkspaceId(session.getId().toString(), workspaceId).orElseThrow();
        assertThat(loaded.getName()).isEqualTo("smoke-test");
    }

    @Test
    void test_returned_session_preserves_all_original_fields() {
        Instant createdAt = Instant.parse("2026-03-01T08:00:00Z");
        Session session = newPendingSession()
            .createdAt(createdAt)
            .status(Session.Status.WARN)
            .reportFileSize(512L)
            .workspaceId(workspaceId)
            .build();

        Session saved = sessionRepository.save(session, workspaceId);

        assertThat(saved.getName()).isEqualTo(session.getName());
        assertThat(saved.getId()).isEqualTo(session.getId());
        assertThat(saved.getState()).isEqualTo(Session.State.PENDING);
        assertThat(saved.getCreatedAt()).isEqualTo(createdAt);
        assertThat(saved.getStatus()).isEqualTo(Session.Status.WARN);
        assertThat(saved.getReportFileSize()).isEqualTo(512L);
        assertThat(saved.getWorkspaceId()).isEqualTo(workspaceId);
    }

    @Test
    void test_save_does_not_mutate_input_session() {
        Session session = newPendingSession().build();

        sessionRepository.save(session, workspaceId);

        assertThat(session.getWorkspaceId()).isNull();
    }

    @ParameterizedTest
    @EnumSource(Session.State.class)
    void test_persists_all_states(Session.State state) {
        Session session = newPendingSession().state(state).build();
        sessionRepository.save(session, workspaceId);

        Session loaded = sessionRepository.findByIdAndWorkspaceId(session.getId().toString(), workspaceId).orElseThrow();
        assertThat(loaded.getState()).isEqualTo(state);
    }

    @ParameterizedTest
    @EnumSource(Session.Status.class)
    void test_persists_all_statuses(Session.Status status) {
        Session session = newPendingSession().status(status).build();
        sessionRepository.save(session, workspaceId);

        Session loaded = sessionRepository.findByIdAndWorkspaceId(session.getId().toString(), workspaceId).orElseThrow();
        assertThat(loaded.getStatus()).isEqualTo(status);
    }

    @Test
    void test_persists_report_size_zero() {
        Session session = newPendingSession().reportFileSize(0L).build();
        sessionRepository.save(session, workspaceId);

        Session loaded = sessionRepository.findByIdAndWorkspaceId(session.getId().toString(), workspaceId).orElseThrow();
        assertThat(loaded.getReportFileSize()).isEqualTo(0L);
    }

    @Test
    void test_throws_when_workspace_id_is_empty_string() {
        Session session = newPendingSession().build();
        assertThatThrownBy(() -> sessionRepository.save(session, ""))
            .isInstanceOf(PersistenceConstraintViolationException.class)
            .satisfies(e -> assertThat(((PersistenceConstraintViolationException) e).getType())
                .isEqualTo(PersistenceConstraintViolationException.Type.FOREIGN_KEY));
    }

    @Test
    void test_persists_class_locations() {
        Session session = newPendingSession()
            .classLocations(List.of("/classes", "/lib/deps.jar"))
            .build();

        sessionRepository.save(session, workspaceId);
        Session loaded = sessionRepository.findByIdAndWorkspaceId(session.getId().toString(), workspaceId).orElseThrow();

        assertThat(loaded.getClassLocations()).containsExactly("/classes", "/lib/deps.jar");
    }

    @Test
    void test_persists_empty_class_locations_by_default() {
        Session session = newPendingSession().build();

        sessionRepository.save(session, workspaceId);
        Session loaded = sessionRepository.findByIdAndWorkspaceId(session.getId().toString(), workspaceId).orElseThrow();

        assertThat(loaded.getClassLocations()).isEmpty();
    }

    @Test
    void test_created_at_is_stored_with_millisecond_precision() {
        Instant withNanos = Instant.parse("2026-06-15T12:00:00.123456789Z");
        Instant truncated = Instant.ofEpochMilli(withNanos.toEpochMilli());

        Session session = newPendingSession().createdAt(withNanos).build();
        sessionRepository.save(session, workspaceId);

        Session loaded = sessionRepository.findByIdAndWorkspaceId(session.getId().toString(), workspaceId).orElseThrow();
        assertThat(loaded.getCreatedAt()).isEqualTo(truncated);
    }
}

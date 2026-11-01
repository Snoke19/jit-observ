package com.observe.session.repository;

import com.observe.session.model.Session;
import com.observe.shared.persistence.sqlite.LiquibaseMigrator;
import com.observe.shared.persistence.sqlite.SqliteDataSource;
import com.observe.shared.persistence.sqlite.statement.JdbcTemplate;
import com.observe.shared.persistence.sqlite.statement.RepositoryException;
import com.observe.workspace.model.Workspace;
import com.observe.workspace.repository.WorkspaceRepository;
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
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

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

        Workspace workspace = new WorkspaceRepository(jdbc, sessionRepository)
            .save("test-workspace", "desc")
            .orElseThrow();
        workspaceId = workspace.id().toString();
    }

    private Session newPendingSession() {
        return Session.builder()
            .id(UUID.randomUUID().toString())
            .name("test-session")
            .createdAt(Instant.now())
            .state(Session.State.PENDING)
            .build();
    }

    @Test
    void test_persists_session_with_pending_state() {
        Session session = newPendingSession();

        Optional<Session> saved = sessionRepository.save(session, workspaceId);

        assertThat(saved).isPresent();
        assertThat(saved.get().getId()).isEqualTo(session.getId());
        assertThat(saved.get().getState()).isEqualTo(Session.State.PENDING);
        assertThat(saved.get().getCreatedAt()).isEqualTo(session.getCreatedAt());
    }

    @Test
    void test_persisted_session_can_be_loaded_back() {
        Session session = newPendingSession();
        sessionRepository.save(session, workspaceId).orElseThrow();

        Session loaded = sessionRepository.findByIdAndWorkspaceId(session.getId(), workspaceId).orElseThrow();

        assertThat(loaded.getId()).isEqualTo(session.getId());
        assertThat(loaded.getState()).isEqualTo(Session.State.PENDING);
        assertThat(loaded.getCreatedAt()).isEqualTo(Instant.ofEpochMilli(session.getCreatedAt().toEpochMilli()));
    }

    @Test
    void test_throws_when_workspace_does_not_exist() {
        Session session = newPendingSession();
        assertThatThrownBy(() -> sessionRepository.save(session, UUID.randomUUID().toString()))
            .isInstanceOf(RepositoryException.class)
            .hasMessageContaining("Update failed");
    }

    @Test
    void test_throws_on_duplicate_id() {
        Session session = newPendingSession();
        sessionRepository.save(session, workspaceId).orElseThrow();

        Session duplicate = Session.builder()
            .id(session.getId())
            .createdAt(Instant.now())
            .state(Session.State.PENDING)
            .build();

        assertThatThrownBy(() -> sessionRepository.save(duplicate, workspaceId))
            .isInstanceOf(RepositoryException.class);
    }

    @Test
    void test_rejects_null_session() {
        assertThatThrownBy(() -> sessionRepository.save(null, workspaceId))
            .isInstanceOf(NullPointerException.class)
            .hasMessageContaining("session");
    }

    @Test
    void test_rejects_null_workspace_id() {
        Session session = newPendingSession();
        assertThatThrownBy(() -> sessionRepository.save(session, null))
            .isInstanceOf(NullPointerException.class)
            .hasMessageContaining("workspaceId");
    }

    @Test
    void test_rejects_null_state() {
        Session session = Session.builder()
            .id(UUID.randomUUID().toString())
            .state(null)
            .build();

        assertThatThrownBy(() -> sessionRepository.save(session, workspaceId))
            .isInstanceOf(NullPointerException.class)
            .hasMessageContaining("session.state");
    }

    @Test
    void test_rejects_null_created_at() {
        Session session = newPendingSession().toBuilder()
            .createdAt(null)
            .build();

        assertThatThrownBy(() -> sessionRepository.save(session, workspaceId))
            .isInstanceOf(NullPointerException.class)
            .hasMessageContaining("session.createdAt");
    }

    @Test
    void test_persists_created_at() {
        Instant createdAt = Instant.parse("2026-01-01T10:00:00Z");
        Session session = newPendingSession().toBuilder()
            .createdAt(createdAt)
            .build();

        sessionRepository.save(session, workspaceId).orElseThrow();
        Session loaded = sessionRepository.findByIdAndWorkspaceId(session.getId(), workspaceId).orElseThrow();

        assertThat(loaded.getCreatedAt()).isEqualTo(createdAt);
    }

    @Test
    void test_persists_optional_fields() {
        Session session = newPendingSession().toBuilder()
            .status(Session.Status.WARN)
            .reportPath("/reports/test.pb")
            .reportSize(1024L)
            .build();

        sessionRepository.save(session, workspaceId).orElseThrow();
        Session loaded = sessionRepository.findByIdAndWorkspaceId(session.getId(), workspaceId).orElseThrow();

        assertThat(loaded.getStatus()).isEqualTo(Session.Status.WARN);
        assertThat(loaded.getReportPath()).isEqualTo("/reports/test.pb");
        assertThat(loaded.getReportSize()).isEqualTo(1024L);
    }

    @Test
    void test_rejects_null_session_id() {
        Session session = Session.builder()
            .state(Session.State.PENDING)
            .build();

        assertThatThrownBy(() -> sessionRepository.save(session, workspaceId))
            .isInstanceOf(NullPointerException.class)
            .hasMessageContaining("session.id");
    }

    @Test
    void test_persists_session_with_null_optional_fields() {
        Session session = newPendingSession().toBuilder()
            .status(null)
            .reportPath(null)
            .reportSize(null)
            .build();

        sessionRepository.save(session, workspaceId).orElseThrow();

        Session loaded = sessionRepository.findByIdAndWorkspaceId(session.getId(), workspaceId).orElseThrow();

        assertThat(loaded.getStatus()).isNull();
        assertThat(loaded.getReportPath()).isNull();
        assertThat(loaded.getReportSize()).isNull();
    }

    @Test
    void test_persists_null_name() {
        Session session = newPendingSession().toBuilder().name(null).build();
        sessionRepository.save(session, workspaceId).orElseThrow();

        Session loaded = sessionRepository.findByIdAndWorkspaceId(session.getId(), workspaceId).orElseThrow();
        assertThat(loaded.getName()).isNull();
    }

    @Test
    void test_persists_non_null_name() {
        Session session = newPendingSession().toBuilder().name("smoke-test").build();
        sessionRepository.save(session, workspaceId).orElseThrow();

        Session loaded = sessionRepository.findByIdAndWorkspaceId(session.getId(), workspaceId).orElseThrow();
        assertThat(loaded.getName()).isEqualTo("smoke-test");
    }

    @Test
    void test_returned_session_preserves_all_original_fields() {
        Instant createdAt = Instant.parse("2026-03-01T08:00:00Z");
        Session session = newPendingSession().toBuilder()
            .createdAt(createdAt)
            .status(Session.Status.WARN)
            .reportPath("/reports/x.pb")
            .reportSize(512L)
            .build();

        Session saved = sessionRepository.save(session, workspaceId).orElseThrow();

        assertThat(saved.getName()).isEqualTo(session.getName());
        assertThat(saved.getId()).isEqualTo(session.getId());
        assertThat(saved.getState()).isEqualTo(Session.State.PENDING);
        assertThat(saved.getCreatedAt()).isEqualTo(createdAt);
        assertThat(saved.getStatus()).isEqualTo(Session.Status.WARN);
        assertThat(saved.getReportPath()).isEqualTo("/reports/x.pb");
        assertThat(saved.getReportSize()).isEqualTo(512L);
        assertThat(saved.getWorkspaceId()).isEqualTo(workspaceId);
    }

    @ParameterizedTest
    @EnumSource(Session.State.class)
    void test_persists_all_states(Session.State state) {
        Session session = newPendingSession().toBuilder().state(state).build();
        sessionRepository.save(session, workspaceId).orElseThrow();

        Session loaded = sessionRepository.findByIdAndWorkspaceId(session.getId(), workspaceId).orElseThrow();
        assertThat(loaded.getState()).isEqualTo(state);
    }

    @ParameterizedTest
    @EnumSource(Session.Status.class)
    void test_persists_all_statuses(Session.Status status) {
        Session session = newPendingSession().toBuilder().status(status).build();
        sessionRepository.save(session, workspaceId).orElseThrow();

        Session loaded = sessionRepository.findByIdAndWorkspaceId(session.getId(), workspaceId).orElseThrow();
        assertThat(loaded.getStatus()).isEqualTo(status);
    }

    @Test
    void test_persists_report_size_zero() {
        Session session = newPendingSession().toBuilder().reportSize(0L).build();
        sessionRepository.save(session, workspaceId).orElseThrow();

        Session loaded = sessionRepository.findByIdAndWorkspaceId(session.getId(), workspaceId).orElseThrow();
        assertThat(loaded.getReportSize()).isEqualTo(0L);
    }

    @Test
    void test_throws_when_workspace_id_is_empty_string() {
        Session session = newPendingSession();
        assertThatThrownBy(() -> sessionRepository.save(session, ""))
            .isInstanceOf(RepositoryException.class)
            .hasMessageContaining("Update failed");
    }

    @Test
    void test_created_at_is_stored_with_millisecond_precision() {
        Instant withNanos = Instant.parse("2026-06-15T12:00:00.123456789Z");
        Instant truncated = Instant.ofEpochMilli(withNanos.toEpochMilli());

        Session session = newPendingSession().toBuilder().createdAt(withNanos).build();
        sessionRepository.save(session, workspaceId).orElseThrow();

        Session loaded = sessionRepository.findByIdAndWorkspaceId(session.getId(), workspaceId).orElseThrow();
        assertThat(loaded.getCreatedAt()).isEqualTo(truncated);
    }
}

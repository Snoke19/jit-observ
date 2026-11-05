package com.observe.session.repository;

import com.observe.session.model.Session;
import com.observe.shared.persistence.jdbc.JdbcTemplate;
import com.observe.shared.persistence.sqlite.LiquibaseMigrator;
import com.observe.shared.persistence.sqlite.SqliteDataSource;
import com.observe.workspace.model.Workspace;
import com.observe.workspace.repository.WorkspaceRepository;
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
        sessionRepository.save(pending, workspaceId).orElseThrow();

        Session returned = sessionRepository.update(Session.builder()
            .id(UUID.fromString(pending.getId().toString()))
            .name(pending.getName())
            .createdAt(pending.getCreatedAt())
            .state(Session.State.RUNNING)
            .build()).orElseThrow();

        assertThat(returned.getWorkspaceId()).isNull();
    }

    @Test
    void test_claimed_session_can_be_completed_with_update() {
        Session pending = newPendingSession();
        sessionRepository.save(pending, workspaceId).orElseThrow();

        assertThat(sessionRepository.claimForProcessing(pending.getId().toString(), workspaceId)).isTrue();

        Session done = Session.builder()
            .id(UUID.fromString(pending.getId().toString()))
            .name(pending.getName())
            .createdAt(pending.getCreatedAt())
            .state(Session.State.DONE)
            .status(Session.Status.OK)
            .reportPath("report.ser")
            .reportFileSize(10L)
            .build();

        assertThat(sessionRepository.update(done)).isPresent();
        Session reloaded = sessionRepository.findByIdAndWorkspaceId(pending.getId().toString(), workspaceId).orElseThrow();
        assertThat(reloaded.getState()).isEqualTo(Session.State.DONE);
        assertThat(reloaded.getReportPath()).isEqualTo("report.ser");
    }

    @Test
    void test_persists_name_update() {
        Session pending = Session.builder()
            .id(UUID.randomUUID())
            .name("original")
            .createdAt(Instant.now())
            .state(Session.State.PENDING)
            .build();
        sessionRepository.save(pending, workspaceId).orElseThrow();

        sessionRepository.update(Session.builder()
            .id(UUID.fromString(pending.getId().toString()))
            .name("updated")
            .createdAt(pending.getCreatedAt())
            .state(Session.State.RUNNING)
            .build()).orElseThrow();

        assertThat(sessionRepository.findByIdAndWorkspaceId(pending.getId().toString(), workspaceId).orElseThrow().getName())
            .isEqualTo("updated");
    }

    @Test
    void test_persists_report_fields_update() {
        Session pending = newPendingSession();
        sessionRepository.save(pending, workspaceId).orElseThrow();

        sessionRepository.update(Session.builder()
            .id(UUID.fromString(pending.getId().toString()))
            .name(pending.getName())
            .createdAt(pending.getCreatedAt())
            .state(Session.State.DONE)
            .reportPath("/reports/final.pb")
            .reportFileSize(2048L)
            .build()).orElseThrow();

        Session reloaded = sessionRepository.findByIdAndWorkspaceId(pending.getId().toString(), workspaceId).orElseThrow();
        assertThat(reloaded.getReportPath()).isEqualTo("/reports/final.pb");
        assertThat(reloaded.getReportFileSize()).isEqualTo(2048L);
    }

    @Test
    void test_persists_report_size_zero_update() {
        Session pending = newPendingSession();
        sessionRepository.save(pending, workspaceId).orElseThrow();

        sessionRepository.update(Session.builder()
            .id(UUID.fromString(pending.getId().toString()))
            .name(pending.getName())
            .createdAt(pending.getCreatedAt())
            .state(Session.State.DONE)
            .reportFileSize(0L)
            .build()).orElseThrow();

        assertThat(sessionRepository.findByIdAndWorkspaceId(pending.getId().toString(), workspaceId).orElseThrow().getReportFileSize())
            .isEqualTo(0L);
    }

    @Test
    void test_persists_status() {
        Session pending = newPendingSession();
        sessionRepository.save(pending, workspaceId).orElseThrow();

        sessionRepository.update(Session.builder()
            .id(UUID.fromString(pending.getId().toString()))
            .name(pending.getName())
            .createdAt(pending.getCreatedAt())
            .state(Session.State.DONE)
            .status(Session.Status.WARN)
            .build()).orElseThrow();

        assertThat(sessionRepository.findByIdAndWorkspaceId(pending.getId().toString(), workspaceId).orElseThrow().getStatus())
            .isEqualTo(Session.Status.WARN);
    }

    @Test
    void test_clears_status_when_set_to_null() {
        Session pending = newPendingSession();
        sessionRepository.save(pending, workspaceId).orElseThrow();

        sessionRepository.update(Session.builder()
            .id(UUID.fromString(pending.getId().toString()))
            .name(pending.getName())
            .createdAt(pending.getCreatedAt())
            .state(Session.State.DONE)
            .status(Session.Status.OK)
            .build()).orElseThrow();

        sessionRepository.update(Session.builder()
            .id(UUID.fromString(pending.getId().toString()))
            .name(pending.getName())
            .createdAt(pending.getCreatedAt())
            .state(Session.State.RUNNING)
            .status(null)
            .build()).orElseThrow();

        assertThat(sessionRepository.findByIdAndWorkspaceId(pending.getId().toString(), workspaceId).orElseThrow().getStatus()).isNull();
    }

    @Test
    void test_returns_empty_for_unknown_id() {
        Session unknown = Session.builder()
            .id(UUID.randomUUID())
            .state(Session.State.PENDING)
            .build();

        assertThat(sessionRepository.update(unknown)).isEmpty();
    }

    @Test
    void test_does_not_overwrite_immutable_fields() {
        Session pending = Session.builder()
            .id(UUID.randomUUID())
            .name("test-session")
            .createdAt(Instant.parse("2026-01-01T10:00:00Z"))
            .state(Session.State.PENDING)
            .build();
        sessionRepository.save(pending, workspaceId).orElseThrow();

        String originalId = pending.getId().toString();

        Session mutated = Session.builder()
            .id(UUID.fromString(pending.getId().toString()))
            .name(pending.getName())
            .createdAt(pending.getCreatedAt())
            .state(Session.State.RUNNING)
            .build();
        sessionRepository.update(mutated).orElseThrow();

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
        sessionRepository.save(pending, workspaceId).orElseThrow();

        Session returned = sessionRepository.update(Session.builder()
            .id(UUID.fromString(pending.getId().toString()))
            .name(pending.getName())
            .createdAt(pending.getCreatedAt())
            .state(Session.State.DONE)
            .status(Session.Status.WARN)
            .reportPath("/reports/r.pb")
            .reportFileSize(512L)
            .build()).orElseThrow();

        assertThat(returned.getId()).isEqualTo(pending.getId());
        assertThat(returned.getName()).isEqualTo("my-session");
        assertThat(returned.getState()).isEqualTo(Session.State.DONE);
        assertThat(returned.getStatus()).isEqualTo(Session.Status.WARN);
        assertThat(returned.getReportPath()).isEqualTo("/reports/r.pb");
        assertThat(returned.getReportFileSize()).isEqualTo(512L);
        assertThat(returned.getWorkspaceId()).isNull();
    }
}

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

public class SessionRepositoryFindByIdAndWorkspaceIdTest {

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

    private Session.SessionBuilder newPendingSession() {
        return Session.builder()
            .id(UUID.randomUUID())
            .name("test-session")
            .createdAt(Instant.now())
            .state(Session.State.PENDING);
    }

    @Test
    void test_returns_empty_for_session_of_other_workspace() {
        UUID id = UUID.randomUUID();
        Instant now = Instant.now();

        String otherWorkspaceId = new WorkspaceRepository(new JdbcTemplate(dataSource))
            .save(Workspace.of(id, "other", "desc", now))
            .id().toString();

        Session session = newPendingSession().build();
        sessionRepository.save(session, workspaceId).orElseThrow();

        assertThat(sessionRepository.findByIdAndWorkspaceId(session.getId().toString(), otherWorkspaceId)).isEmpty();
    }

    @Test
    void test_returns_empty_for_unknown_session() {
        assertThat(sessionRepository.findByIdAndWorkspaceId(UUID.randomUUID().toString(), workspaceId)).isEmpty();
    }

    @Test
    void test_returns_empty_for_unknown_workspace() {
        Session session = newPendingSession().build();
        sessionRepository.save(session, workspaceId).orElseThrow();

        assertThat(sessionRepository.findByIdAndWorkspaceId(session.getId().toString(), UUID.randomUUID().toString())).isEmpty();
    }

    @Test
    void test_rejects_null_session_id() {
        assertThatThrownBy(() -> sessionRepository.findByIdAndWorkspaceId(null, workspaceId))
            .isInstanceOf(NullPointerException.class)
            .hasMessageContaining("sessionId");
    }

    @Test
    void test_rejects_null_workspace_id() {
        assertThatThrownBy(() -> sessionRepository.findByIdAndWorkspaceId(UUID.randomUUID().toString(), null))
            .isInstanceOf(NullPointerException.class)
            .hasMessageContaining("workspaceId");
    }

    @Test
    void test_returns_session_with_all_fields() {
        Session session = newPendingSession()
            .name("my-session")
            .createdAt(Instant.parse("2026-01-01T10:00:00Z"))
            .status(Session.Status.WARN)
            .reportPath("/reports/r.pb")
            .reportFileSize(1024L)
            .build();
        sessionRepository.save(session, workspaceId).orElseThrow();

        Session loaded = sessionRepository.findByIdAndWorkspaceId(session.getId().toString(), workspaceId).orElseThrow();

        assertThat(loaded.getId()).isEqualTo(session.getId());
        assertThat(loaded.getName()).isEqualTo("my-session");
        assertThat(loaded.getWorkspaceId()).isEqualTo(workspaceId);
        assertThat(loaded.getState()).isEqualTo(Session.State.PENDING);
        assertThat(loaded.getStatus()).isEqualTo(Session.Status.WARN);
        assertThat(loaded.getCreatedAt()).isEqualTo(Instant.parse("2026-01-01T10:00:00Z"));
        assertThat(loaded.getReportPath()).isEqualTo("/reports/r.pb");
        assertThat(loaded.getReportFileSize()).isEqualTo(1024L);
    }

    @Test
    void test_returns_only_requested_session_when_multiple_exist() {
        Session first = newPendingSession().build();
        Session second = newPendingSession().build();
        sessionRepository.save(first, workspaceId).orElseThrow();
        sessionRepository.save(second, workspaceId).orElseThrow();

        Session loaded = sessionRepository.findByIdAndWorkspaceId(second.getId().toString(), workspaceId).orElseThrow();

        assertThat(loaded.getId()).isEqualTo(second.getId());
    }
}

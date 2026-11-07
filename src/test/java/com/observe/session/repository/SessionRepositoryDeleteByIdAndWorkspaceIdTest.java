package com.observe.session.repository;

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

public class SessionRepositoryDeleteByIdAndWorkspaceIdTest {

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
    void test_removes_session_in_owning_workspace() {
        Session session = newPendingSession();
        sessionRepository.save(session, workspaceId).orElseThrow();

        assertThat(sessionRepository.deleteByIdAndWorkspaceId(session.getId().toString(), workspaceId)).isTrue();
        assertThat(sessionRepository.findByIdAndWorkspaceId(session.getId().toString(), workspaceId)).isEmpty();
    }

    @Test
    void test_does_not_remove_session_of_other_workspace() {
        UUID id = UUID.randomUUID();
        Instant now = Instant.now();

        String otherWorkspaceId = new WorkspaceRepository(new JdbcTemplate(dataSource))
            .save(Workspace.of(id, "other", "desc", now))
            .id().toString();

        Session session = newPendingSession();
        sessionRepository.save(session, workspaceId).orElseThrow();

        assertThat(sessionRepository.deleteByIdAndWorkspaceId(session.getId().toString(), otherWorkspaceId)).isFalse();
        assertThat(sessionRepository.findByIdAndWorkspaceId(session.getId().toString(), workspaceId)).isPresent();
    }

    @Test
    void test_returns_false_for_unknown_session() {
        assertThat(sessionRepository.deleteByIdAndWorkspaceId(UUID.randomUUID().toString(), workspaceId)).isFalse();
    }

    @Test
    void test_returns_false_for_unknown_workspace() {
        Session session = newPendingSession();
        sessionRepository.save(session, workspaceId).orElseThrow();

        assertThat(sessionRepository.deleteByIdAndWorkspaceId(session.getId().toString(), UUID.randomUUID().toString())).isFalse();
        assertThat(sessionRepository.findByIdAndWorkspaceId(session.getId().toString(), workspaceId)).isPresent();
    }

    @Test
    void test_rejects_null_session_id() {
        assertThatThrownBy(() -> sessionRepository.deleteByIdAndWorkspaceId(null, workspaceId))
            .isInstanceOf(NullPointerException.class)
            .hasMessageContaining("sessionId");
    }

    @Test
    void test_rejects_null_workspace_id() {
        assertThatThrownBy(() -> sessionRepository.deleteByIdAndWorkspaceId(UUID.randomUUID().toString(), null))
            .isInstanceOf(NullPointerException.class)
            .hasMessageContaining("workspaceId");
    }

    @Test
    void test_removes_only_target_session_when_multiple_exist() {
        Session first = newPendingSession();
        Session second = newPendingSession();
        sessionRepository.save(first, workspaceId).orElseThrow();
        sessionRepository.save(second, workspaceId).orElseThrow();

        sessionRepository.deleteByIdAndWorkspaceId(first.getId().toString(), workspaceId);

        assertThat(sessionRepository.findByIdAndWorkspaceId(first.getId().toString(), workspaceId)).isEmpty();
        assertThat(sessionRepository.findByIdAndWorkspaceId(second.getId().toString(), workspaceId)).isPresent();
    }

    @Test
    void test_returns_false_on_second_delete() {
        Session session = newPendingSession();
        sessionRepository.save(session, workspaceId).orElseThrow();

        sessionRepository.deleteByIdAndWorkspaceId(session.getId().toString(), workspaceId);

        assertThat(sessionRepository.deleteByIdAndWorkspaceId(session.getId().toString(), workspaceId)).isFalse();
    }
}

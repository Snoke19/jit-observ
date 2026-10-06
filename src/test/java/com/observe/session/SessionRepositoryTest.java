package com.observe.session;

import com.observe.session.model.Session;
import com.observe.shared.persistence.sqlite.LiquibaseMigrator;
import com.observe.shared.persistence.sqlite.SqliteDataSource;
import com.observe.shared.persistence.sqlite.statement.JdbcTemplate;
import com.observe.shared.persistence.sqlite.statement.RepositoryException;
import com.observe.workspace.Workspace;
import com.observe.workspace.WorkspaceRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SessionRepositoryTest {

    @TempDir
    private Path tempDir;

    private SqliteDataSource dataSource;
    private SessionRepository sessions;
    private String workspaceId;

    @BeforeEach
    void setUp() throws SQLException {
        dataSource = new SqliteDataSource(tempDir.resolve("test.db"));

        try (Connection connection = dataSource.openConnection()) {
            LiquibaseMigrator.migrate(connection);
        }

        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        sessions = new SessionRepository(jdbc);

        Workspace workspace = new WorkspaceRepository(jdbc, sessions)
            .save("test-workspace", "desc")
            .orElseThrow();
        workspaceId = workspace.getId().toString();
    }

    private Session newPendingSession() {
        return Session.pending(UUID.randomUUID().toString(), "test-session");
    }

    private String rawCompletedAt(String sessionId) throws SQLException {
        try (Connection c = dataSource.openConnection();
             PreparedStatement ps = c.prepareStatement("SELECT completed_at FROM sessions WHERE id = ?")) {
            ps.setString(1, sessionId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getString("completed_at") : null;
            }
        }
    }

    @Nested
    @DisplayName("save")
    class Save {

        @Test
        void test_persists_session_with_pending_state() {
            Session session = newPendingSession();

            Optional<Session> saved = sessions.save(workspaceId, session);

            assertThat(saved).isPresent();
            assertThat(saved.get().getId()).isEqualTo(session.getId());
            assertThat(saved.get().getState()).isEqualTo(Session.State.PENDING);
            assertThat(saved.get().getLoadedAt()).isEqualTo(session.getLoadedAt());
        }

        @Test
        void test_persisted_session_can_be_loaded_back() {
            Session session = newPendingSession();
            sessions.save(workspaceId, session).orElseThrow();

            Session loaded = sessions.findById(session.getId()).orElseThrow();

            assertThat(loaded.getId()).isEqualTo(session.getId());
            assertThat(loaded.getState()).isEqualTo(Session.State.PENDING);
            assertThat(loaded.getLoadedAt()).isEqualTo(session.getLoadedAt());
        }

        @Test
        void test_throws_when_workspace_does_not_exist() {
            assertThatThrownBy(() -> sessions.save(UUID.randomUUID().toString(), newPendingSession()))
                .isInstanceOf(RepositoryException.class)
                .hasMessageContaining("Update failed");
        }

        @Test
        void test_throws_on_duplicate_id() {
            Session session = newPendingSession();
            sessions.save(workspaceId, session).orElseThrow();

            Session duplicate = Session.builder()
                .id(session.getId())
                .loadedAt(Instant.now())
                .state(Session.State.PENDING)
                .build();

            assertThatThrownBy(() -> sessions.save(workspaceId, duplicate))
                .isInstanceOf(RepositoryException.class)
                .hasMessageContaining("Update failed");
        }

        @Test
        void test_rejects_null_workspace_id() {
            assertThatThrownBy(() -> sessions.save(null, newPendingSession()))
                .isInstanceOf(NullPointerException.class)
                .hasMessageContaining("workspaceId");
        }

        @Test
        void test_rejects_null_session() {
            assertThatThrownBy(() -> sessions.save(workspaceId, null))
                .isInstanceOf(NullPointerException.class)
                .hasMessageContaining("session");
        }

        @Test
        void test_rejects_null_loaded_at() {
            Session noLoadedAt = Session.builder()
                .id(UUID.randomUUID().toString())
                .state(Session.State.PENDING)
                .build();

            assertThatThrownBy(() -> sessions.save(workspaceId, noLoadedAt))
                .isInstanceOf(NullPointerException.class)
                .hasMessageContaining("session.loadedAt");
        }
    }

    @Nested
    @DisplayName("findById")
    class FindById {

        @Test
        void test_returns_empty_for_unknown_id() {
            assertThat(sessions.findById(UUID.randomUUID().toString())).isEmpty();
        }

        @Test
        void test_returns_empty_for_malformed_id() {
            assertThat(sessions.findById("not-a-uuid")).isEmpty();
        }

        @Test
        void test_maps_all_persisted_fields() {
            Session session = newPendingSession();
            sessions.save(workspaceId, session).orElseThrow();

            Session loaded = sessions.findById(session.getId()).orElseThrow();

            assertThat(loaded.getId()).isEqualTo(session.getId());
            assertThat(loaded.getState()).isEqualTo(Session.State.PENDING);
            assertThat(loaded.getLoadedAt()).isEqualTo(session.getLoadedAt());
            assertThat(loaded.getStatus()).isNull();
            assertThat(loaded.getReportPath()).isNull();
            assertThat(loaded.getReportSize()).isNull();
            assertThat(loaded.hasReport()).isFalse();
        }

        @Test
        void test_rejects_null_id() {
            assertThatThrownBy(() -> sessions.findById(null))
                .isInstanceOf(NullPointerException.class);
        }
    }

    @Nested
    @DisplayName("findByIdAndWorkspaceId")
    class FindByIdAndWorkspaceId {

        @Test
        void test_returns_session_in_owning_workspace() {
            Session session = newPendingSession();
            sessions.save(workspaceId, session).orElseThrow();

            Session loaded = sessions.findByIdAndWorkspaceId(session.getId(), workspaceId).orElseThrow();

            assertThat(loaded.getId()).isEqualTo(session.getId());
            assertThat(loaded.getWorkspaceId()).isEqualTo(workspaceId);
        }

        @Test
        void test_returns_empty_for_session_of_other_workspace() {
            String otherWorkspaceId = new WorkspaceRepository(
                new JdbcTemplate(dataSource), sessions)
                .save("other", "desc")
                .orElseThrow()
                .getId()
                .toString();

            Session session = newPendingSession();
            sessions.save(workspaceId, session).orElseThrow();

            assertThat(sessions.findByIdAndWorkspaceId(session.getId(), otherWorkspaceId)).isEmpty();
        }

        @Test
        void test_returns_empty_for_unknown_session() {
            assertThat(sessions.findByIdAndWorkspaceId(UUID.randomUUID().toString(), workspaceId)).isEmpty();
        }

        @Test
        void test_returns_empty_for_unknown_workspace() {
            Session session = newPendingSession();
            sessions.save(workspaceId, session).orElseThrow();

            assertThat(sessions.findByIdAndWorkspaceId(session.getId(), UUID.randomUUID().toString())).isEmpty();
        }

        @Test
        void test_rejects_null_session_id() {
            assertThatThrownBy(() -> sessions.findByIdAndWorkspaceId(null, workspaceId))
                .isInstanceOf(NullPointerException.class);
        }

        @Test
        void test_rejects_null_workspace_id() {
            assertThatThrownBy(() -> sessions.findByIdAndWorkspaceId(UUID.randomUUID().toString(), null))
                .isInstanceOf(NullPointerException.class);
        }
    }

    @Nested
    @DisplayName("findByWorkspaceId")
    class FindByWorkspaceId {

        @Test
        void test_returns_empty_for_workspace_without_sessions() {
            assertThat(sessions.findByWorkspaceId(workspaceId)).isEmpty();
        }

        @Test
        void test_returns_empty_for_unknown_workspace() {
            assertThat(sessions.findByWorkspaceId(UUID.randomUUID().toString())).isEmpty();
        }

        @Test
        void test_returns_all_sessions_of_workspace() {
            sessions.save(workspaceId, newPendingSession()).orElseThrow();
            sessions.save(workspaceId, newPendingSession()).orElseThrow();
            sessions.save(workspaceId, newPendingSession()).orElseThrow();

            assertThat(sessions.findByWorkspaceId(workspaceId)).hasSize(3);
        }

        @Test
        void test_does_not_return_sessions_of_other_workspaces() {
            String otherWorkspaceId = new WorkspaceRepository(
                new JdbcTemplate(dataSource), sessions)
                .save("other", "desc")
                .orElseThrow()
                .getId()
                .toString();

            sessions.save(workspaceId, newPendingSession()).orElseThrow();
            sessions.save(otherWorkspaceId, newPendingSession()).orElseThrow();

            assertThat(sessions.findByWorkspaceId(workspaceId)).hasSize(1);
            assertThat(sessions.findByWorkspaceId(otherWorkspaceId)).hasSize(1);
        }

        @Test
        void test_orders_by_created_at_ascending() throws InterruptedException {
            Session first = newPendingSession();
            Session second = newPendingSession();
            Session third = newPendingSession();

            sessions.save(workspaceId, first).orElseThrow();
            Thread.sleep(5);
            sessions.save(workspaceId, second).orElseThrow();
            Thread.sleep(5);
            sessions.save(workspaceId, third).orElseThrow();

            List<Session> ordered = sessions.findByWorkspaceId(workspaceId);

            assertThat(ordered)
                .extracting(Session::getId)
                .containsExactly(first.getId(), second.getId(), third.getId());
        }

        @Test
        void test_rejects_null_workspace_id() {
            assertThatThrownBy(() -> sessions.findByWorkspaceId(null))
                .isInstanceOf(NullPointerException.class);
        }
    }

    @Nested
    @DisplayName("update")
    class Update {

        @Test
        void test_sets_completed_at_when_done() throws SQLException {
            Session pending = newPendingSession();
            sessions.save(workspaceId, pending).orElseThrow();

            assertThat(rawCompletedAt(pending.getId())).isNull();

            sessions.update(pending.toBuilder().state(Session.State.DONE).build()).orElseThrow();

            assertThat(rawCompletedAt(pending.getId())).isNotNull();
        }

        @Test
        void test_clears_completed_at_when_not_done() throws SQLException {
            Session pending = newPendingSession();
            sessions.save(workspaceId, pending).orElseThrow();

            sessions.update(pending.toBuilder().state(Session.State.DONE).build()).orElseThrow();
            assertThat(rawCompletedAt(pending.getId())).isNotNull();

            sessions.update(pending.toBuilder().state(Session.State.RUNNING).build()).orElseThrow();
            assertThat(rawCompletedAt(pending.getId())).isNull();
        }

        @Test
        void test_persists_status() {
            Session pending = newPendingSession();
            sessions.save(workspaceId, pending).orElseThrow();

            sessions.update(pending.toBuilder()
                .state(Session.State.DONE)
                .status(Session.Status.WARN)
                .build()).orElseThrow();

            assertThat(sessions.findById(pending.getId()).orElseThrow().getStatus())
                .isEqualTo(Session.Status.WARN);
        }

        @Test
        void test_clears_status_when_set_to_null() {
            Session pending = newPendingSession();
            sessions.save(workspaceId, pending).orElseThrow();

            sessions.update(pending.toBuilder()
                .state(Session.State.DONE)
                .status(Session.Status.OK)
                .build()).orElseThrow();

            sessions.update(pending.toBuilder()
                .state(Session.State.RUNNING)
                .status(null)
                .build()).orElseThrow();

            assertThat(sessions.findById(pending.getId()).orElseThrow().getStatus()).isNull();
        }

        @Test
        void test_returns_empty_for_unknown_id() {
            Session unknown = Session.builder()
                .id(UUID.randomUUID().toString())
                .loadedAt(Instant.now())
                .state(Session.State.PENDING)
                .build();

            assertThat(sessions.update(unknown)).isEmpty();
        }

        @Test
        void test_does_not_overwrite_immutable_fields() {
            Session pending = newPendingSession();
            sessions.save(workspaceId, pending).orElseThrow();

            Instant originalLoadedAt = pending.getLoadedAt();
            String originalId = pending.getId();

            Session mutated = pending.toBuilder()
                .state(Session.State.RUNNING)
                .loadedAt(Instant.now().plusSeconds(3600))
                .build();
            sessions.update(mutated).orElseThrow();

            Session reloaded = sessions.findById(originalId).orElseThrow();
            assertThat(reloaded.getLoadedAt()).isEqualTo(originalLoadedAt);
        }

        @Test
        void test_rejects_null_session() {
            assertThatThrownBy(() -> sessions.update(null))
                .isInstanceOf(NullPointerException.class);
        }
    }

    @Nested
    @DisplayName("delete")
    class Delete {

        @Test
        void test_removes_session() {
            Session session = newPendingSession();
            sessions.save(workspaceId, session).orElseThrow();

            assertThat(sessions.delete(session.getId())).isTrue();
            assertThat(sessions.findById(session.getId())).isEmpty();
        }

        @Test
        void test_returns_false_for_unknown_id() {
            assertThat(sessions.delete(UUID.randomUUID().toString())).isFalse();
        }

        @Test
        void test_is_idempotent_for_repeated_calls() {
            Session session = newPendingSession();
            sessions.save(workspaceId, session).orElseThrow();

            assertThat(sessions.delete(session.getId())).isTrue();
            assertThat(sessions.delete(session.getId())).isFalse();
        }

        @Test
        void test_does_not_affect_other_sessions() {
            Session first = newPendingSession();
            Session second = newPendingSession();
            sessions.save(workspaceId, first).orElseThrow();
            sessions.save(workspaceId, second).orElseThrow();

            sessions.delete(first.getId());

            assertThat(sessions.findById(second.getId())).isPresent();
        }

        @Test
        void test_rejects_null_id() {
            assertThatThrownBy(() -> sessions.delete(null))
                .isInstanceOf(NullPointerException.class);
        }
    }

    @Nested
    @DisplayName("deleteByIdAndWorkspaceId")
    class DeleteByIdAndWorkspaceId {

        @Test
        void test_removes_session_in_owning_workspace() {
            Session session = newPendingSession();
            sessions.save(workspaceId, session).orElseThrow();

            assertThat(sessions.deleteByIdAndWorkspaceId(session.getId(), workspaceId)).isTrue();
            assertThat(sessions.findById(session.getId())).isEmpty();
        }

        @Test
        void test_does_not_remove_session_of_other_workspace() {
            String otherWorkspaceId = new WorkspaceRepository(
                new JdbcTemplate(dataSource), sessions)
                .save("other", "desc")
                .orElseThrow()
                .getId()
                .toString();

            Session session = newPendingSession();
            sessions.save(workspaceId, session).orElseThrow();

            assertThat(sessions.deleteByIdAndWorkspaceId(session.getId(), otherWorkspaceId)).isFalse();
            assertThat(sessions.findById(session.getId())).isPresent();
        }

        @Test
        void test_returns_false_for_unknown_session() {
            assertThat(sessions.deleteByIdAndWorkspaceId(UUID.randomUUID().toString(), workspaceId)).isFalse();
        }

        @Test
        void test_returns_false_for_unknown_workspace() {
            Session session = newPendingSession();
            sessions.save(workspaceId, session).orElseThrow();

            assertThat(sessions.deleteByIdAndWorkspaceId(session.getId(), UUID.randomUUID().toString())).isFalse();
            assertThat(sessions.findById(session.getId())).isPresent();
        }

        @Test
        void test_rejects_null_session_id() {
            assertThatThrownBy(() -> sessions.deleteByIdAndWorkspaceId(null, workspaceId))
                .isInstanceOf(NullPointerException.class);
        }

        @Test
        void test_rejects_null_workspace_id() {
            assertThatThrownBy(() -> sessions.deleteByIdAndWorkspaceId(UUID.randomUUID().toString(), null))
                .isInstanceOf(NullPointerException.class);
        }
    }
}
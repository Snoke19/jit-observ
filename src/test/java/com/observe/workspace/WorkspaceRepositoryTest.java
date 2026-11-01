package com.observe.workspace;

import com.observe.session.model.Session;
import com.observe.session.repository.SessionRepository;
import com.observe.shared.persistence.sqlite.LiquibaseMigrator;
import com.observe.shared.persistence.sqlite.SqliteDataSource;
import com.observe.shared.persistence.sqlite.statement.JdbcTemplate;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class WorkspaceRepositoryTest {

    @TempDir
    private Path tempDir;

    private WorkspaceRepository workspaces;
    private SessionRepository sessions;

    @BeforeEach
    void setUp() throws SQLException {
        SqliteDataSource dataSource = new SqliteDataSource(tempDir.resolve("test.db"));

        try (Connection connection = dataSource.openConnection()) {
            LiquibaseMigrator.migrate(connection);
        }

        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        sessions = new SessionRepository(jdbc);
        workspaces = new WorkspaceRepository(jdbc, sessions);
    }

    @Nested
    @DisplayName("save")
    class Save {

        @Test
        void test_returns_workspace_with_generated_id_and_name() {
            Optional<Workspace> saved = workspaces.save("my-workspace", "a description");

            assertThat(saved).isPresent();
            Workspace ws = saved.get();
            assertThat(ws.getId()).isNotNull();
            assertThat(ws.getName()).isEqualTo("my-workspace");
            assertThat(ws.getDescription()).isEqualTo("a description");
            assertThat(ws.getCreatedAt()).isNotNull();
            assertThat(ws.getSessions()).isEmpty();
        }

        @Test
        void test_generates_unique_id_per_call() {
            UUID first = workspaces.save("a", "d").orElseThrow().getId();
            UUID second = workspaces.save("b", "d").orElseThrow().getId();

            assertThat(first).isNotEqualTo(second);
        }

        @Test
        void test_persists_workspace_so_it_can_be_loaded_back() {
            Workspace saved = workspaces.save("persisted", "desc").orElseThrow();

            Workspace loaded = workspaces.findById(saved.getId().toString()).orElseThrow();

            assertThat(loaded.getName()).isEqualTo("persisted");
            assertThat(loaded.getDescription()).isEqualTo("desc");
            assertThat(loaded.getCreatedAt()).isEqualTo(saved.getCreatedAt());
        }

        @Test
        void test_rejects_null_name() {
            assertThatThrownBy(() -> workspaces.save(null, "desc"))
                .isInstanceOf(NullPointerException.class)
                .hasMessageContaining("name");
        }
    }

    @Nested
    @DisplayName("findById")
    class FindById {

        @Test
        void test_returns_empty_when_id_does_not_exist() {
            assertThat(workspaces.findById(UUID.randomUUID().toString())).isEmpty();
        }

        @Test
        void test_returns_empty_for_malformed_uuid() {
            assertThat(workspaces.findById("not-a-uuid")).isEmpty();
        }

        @Test
        void test_returns_workspace_with_all_fields() {
            Workspace saved = workspaces.save("name", "description").orElseThrow();

            Workspace loaded = workspaces.findById(saved.getId().toString()).orElseThrow();

            assertThat(loaded.getId()).isEqualTo(saved.getId());
            assertThat(loaded.getName()).isEqualTo("name");
            assertThat(loaded.getDescription()).isEqualTo("description");
            assertThat(loaded.getCreatedAt()).isEqualTo(saved.getCreatedAt());
        }

        @Test
        void test_rejects_null_id() {
            assertThatThrownBy(() -> workspaces.findById(null))
                .isInstanceOf(NullPointerException.class);
        }
    }

    @Nested
    @DisplayName("addSession")
    class AddSession {

        @Test
        void test_adds_session_to_existing_workspace() {
            Workspace saved = workspaces.save("name", "desc").orElseThrow();

            Optional<Workspace> updated = workspaces.addSession(saved.getId().toString());

            assertThat(updated).isPresent();
            assertThat(updated.get().getSessions()).hasSize(1);
        }

        @Test
        void test_new_session_has_generated_id() {
            Workspace saved = workspaces.save("name", "desc").orElseThrow();
            Workspace updated = workspaces.addSession(saved.getId().toString()).orElseThrow();

            assertThat(updated.getSessions().get(0).id()).isNotNull();
        }

        @Test
        void test_multiple_sessions_accumulate() {
            Workspace saved = workspaces.save("name", "desc").orElseThrow();

            workspaces.addSession(saved.getId().toString()).orElseThrow();
            workspaces.addSession(saved.getId().toString()).orElseThrow();
            Workspace afterThree = workspaces.addSession(saved.getId().toString()).orElseThrow();

            assertThat(afterThree.getSessions()).hasSize(3);
        }

        @Test
        void test_sessions_have_distinct_ids() {
            Workspace saved = workspaces.save("name", "desc").orElseThrow();

            workspaces.addSession(saved.getId().toString()).orElseThrow();
            Workspace afterTwo = workspaces.addSession(saved.getId().toString()).orElseThrow();

            UUID first = afterTwo.getSessions().get(0).id();
            UUID second = afterTwo.getSessions().get(1).id();
            assertThat(first).isNotEqualTo(second);
        }

        @Test
        void test_returns_empty_when_workspace_does_not_exist() {
            assertThat(workspaces.addSession(UUID.randomUUID().toString())).isEmpty();
        }

        @Test
        void test_does_not_affect_other_workspaces() {
            Workspace first = workspaces.save("first", "d").orElseThrow();
            Workspace second = workspaces.save("second", "d").orElseThrow();

            workspaces.addSession(first.getId().toString()).orElseThrow();

            Workspace reloadedSecond = workspaces.findById(second.getId().toString()).orElseThrow();
            assertThat(reloadedSecond.getSessions()).isEmpty();
        }

        @Test
        void test_persists_session_in_session_repository() {
            Workspace saved = workspaces.save("name", "desc").orElseThrow();

            workspaces.addSession(saved.getId().toString()).orElseThrow();

            List<Session> persisted = sessions.findByWorkspaceId(saved.getId().toString());
            assertThat(persisted).hasSize(1);
            assertThat(persisted.get(0).getState()).isEqualTo(Session.State.PENDING);
        }

        @Test
        void test_rejects_null_workspace_id() {
            assertThatThrownBy(() -> workspaces.addSession(null))
                .isInstanceOf(NullPointerException.class)
                .hasMessageContaining("workspaceId");
        }
    }
}
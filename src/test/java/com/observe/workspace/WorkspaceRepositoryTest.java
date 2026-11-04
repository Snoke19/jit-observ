package com.observe.workspace;

import com.observe.session.model.Session;
import com.observe.session.repository.SessionRepository;
import com.observe.shared.persistence.sqlite.LiquibaseMigrator;
import com.observe.shared.persistence.sqlite.SqliteDataSource;
import com.observe.shared.persistence.sqlite.statement.JdbcTemplate;
import com.observe.workspace.model.Workspace;
import com.observe.workspace.repository.WorkspaceRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.Comparator;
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
            assertThat(ws.id()).isNotNull();
            assertThat(ws.name()).isEqualTo("my-workspace");
            assertThat(ws.description()).isEqualTo("a description");
            assertThat(ws.createdAt()).isNotNull();
            assertThat(ws.sessions()).isEmpty();
        }

        @Test
        void test_generates_unique_id_per_call() {
            UUID first = workspaces.save("a", "d").orElseThrow().id();
            UUID second = workspaces.save("b", "d").orElseThrow().id();

            assertThat(first).isNotEqualTo(second);
        }

        @Test
        void test_persists_workspace_so_it_can_be_loaded_back() {
            Workspace saved = workspaces.save("persisted", "desc").orElseThrow();

            Workspace loaded = workspaces.findById(saved.id().toString()).orElseThrow();

            assertThat(loaded.name()).isEqualTo("persisted");
            assertThat(loaded.description()).isEqualTo("desc");
            assertThat(loaded.createdAt()).isEqualTo(saved.createdAt());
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

            Workspace loaded = workspaces.findById(saved.id().toString()).orElseThrow();

            assertThat(loaded.id()).isEqualTo(saved.id());
            assertThat(loaded.name()).isEqualTo("name");
            assertThat(loaded.description()).isEqualTo("description");
            assertThat(loaded.createdAt()).isEqualTo(saved.createdAt());
        }

        @Test
        void test_rejects_null_id() {
            assertThatThrownBy(() -> workspaces.findById(null))
                .isInstanceOf(NullPointerException.class);
        }
    }

    @Nested
    @DisplayName("findAll")
    class FindAll {

        @Test
        void test_groups_sessions_by_workspace_and_keeps_documented_order() {
            Workspace first = workspaces.save("first", "d").orElseThrow();
            Workspace second = workspaces.save("second", "d").orElseThrow();
            workspaces.addSession(second.id().toString()).orElseThrow();
            workspaces.addSession(second.id().toString()).orElseThrow();

            List<Workspace> all = workspaces.findAll();

            assertThat(all).hasSize(2);
            assertThat(all).extracting(Workspace::id).containsExactlyInAnyOrder(first.id(), second.id());
            assertThat(all.stream().filter(w -> w.id().equals(first.id())).findFirst().orElseThrow().sessions()).isEmpty();
            assertThat(all.stream().filter(w -> w.id().equals(second.id())).findFirst().orElseThrow().sessions()).hasSize(2);
            assertThat(all).isSortedAccordingTo(
                Comparator.comparing(Workspace::createdAt).thenComparing(Workspace::id));
        }
    }

    @Nested
    @DisplayName("addSession")
    class AddSession {

        @Test
        void test_adds_session_to_existing_workspace() {
            Workspace saved = workspaces.save("name", "desc").orElseThrow();

            Optional<Workspace> updated = workspaces.addSession(saved.id().toString());

            assertThat(updated).isPresent();
            assertThat(updated.get().sessions()).hasSize(1);
        }

        @Test
        void test_new_session_has_generated_id() {
            Workspace saved = workspaces.save("name", "desc").orElseThrow();
            Workspace updated = workspaces.addSession(saved.id().toString()).orElseThrow();

            assertThat(updated.sessions().get(0).id()).isNotNull();
        }

        @Test
        void test_multiple_sessions_accumulate() {
            Workspace saved = workspaces.save("name", "desc").orElseThrow();

            workspaces.addSession(saved.id().toString()).orElseThrow();
            workspaces.addSession(saved.id().toString()).orElseThrow();
            Workspace afterThree = workspaces.addSession(saved.id().toString()).orElseThrow();

            assertThat(afterThree.sessions()).hasSize(3);
        }

        @Test
        void test_sessions_have_distinct_ids() {
            Workspace saved = workspaces.save("name", "desc").orElseThrow();

            workspaces.addSession(saved.id().toString()).orElseThrow();
            Workspace afterTwo = workspaces.addSession(saved.id().toString()).orElseThrow();

            UUID first = afterTwo.sessions().get(0).id();
            UUID second = afterTwo.sessions().get(1).id();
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

            workspaces.addSession(first.id().toString()).orElseThrow();

            Workspace reloadedSecond = workspaces.findById(second.id().toString()).orElseThrow();
            assertThat(reloadedSecond.sessions()).isEmpty();
        }

        @Test
        void test_persists_session_in_session_repository() {
            Workspace saved = workspaces.save("name", "desc").orElseThrow();

            workspaces.addSession(saved.id().toString()).orElseThrow();

            List<Session> persisted = sessions.findByWorkspaceId(saved.id().toString());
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
package com.observe.workspace;

import com.observe.session.model.Session;
import com.observe.session.repository.SessionRepository;
import com.observe.shared.persistence.jdbc.ConnectionProvider;
import com.observe.shared.persistence.jdbc.JdbcException;
import com.observe.shared.persistence.jdbc.JdbcTemplate;
import com.observe.shared.persistence.sqlite.LiquibaseMigrator;
import com.observe.shared.persistence.sqlite.SqliteDataSource;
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
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import java.util.function.Function;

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
        workspaces = new WorkspaceRepository(jdbc);
    }

    @Nested
    @DisplayName("save")
    class Save {

        @Test
        void test_returns_workspace_with_generated_id_and_name() {
            Workspace saved = workspaces.save("my-workspace", "a description");

            assertThat(saved.id()).isNotNull();
            assertThat(saved.name()).isEqualTo("my-workspace");
            assertThat(saved.description()).isEqualTo("a description");
            assertThat(saved.createdAt()).isNotNull();
            assertThat(saved.sessions()).isEmpty();
        }

        @Test
        void test_generates_unique_id_per_call() {
            UUID first = workspaces.save("a", "d").id();
            UUID second = workspaces.save("b", "d").id();

            assertThat(first).isNotEqualTo(second);
        }

        @Test
        void test_persists_workspace_so_it_can_be_loaded_back() {
            Workspace saved = workspaces.save("persisted", "desc");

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
        void test_returns_workspace_with_all_fields_and_no_sessions() {
            Workspace saved = workspaces.save("name", "description");

            Workspace loaded = workspaces.findById(saved.id().toString()).orElseThrow();

            assertThat(loaded.id()).isEqualTo(saved.id());
            assertThat(loaded.name()).isEqualTo("name");
            assertThat(loaded.description()).isEqualTo("description");
            assertThat(loaded.createdAt()).isEqualTo(saved.createdAt());
            assertThat(loaded.sessions()).isEmpty();
        }

        @Test
        void test_aggregates_all_session_rows_into_one_workspace() {
            Workspace saved = workspaces.save("name", "description");
            String workspaceId = saved.id().toString();

            UUID earlier = saveSession(workspaceId, Instant.parse("2026-01-01T00:00:00Z"));
            UUID later = saveSession(workspaceId, Instant.parse("2026-01-02T00:00:00Z"));

            Workspace loaded = workspaces.findById(workspaceId).orElseThrow();

            assertThat(loaded.sessions())
                .extracting(Workspace.SessionInfo::id)
                .containsExactly(later, earlier);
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
        void test_returns_empty_list_when_no_workspaces_exist() {
            assertThat(workspaces.findAll()).isEmpty();
        }

        @Test
        void test_groups_sessions_by_workspace_and_keeps_documented_order() {
            Workspace first = workspaces.save("first", "d");
            Workspace second = workspaces.save("second", "d");
            saveSession(second.id().toString(), Instant.parse("2026-01-01T00:00:00Z"));
            saveSession(second.id().toString(), Instant.parse("2026-01-02T00:00:00Z"));

            List<Workspace> all = workspaces.findAll();

            assertThat(all).hasSize(2);
            assertThat(all).extracting(Workspace::id).containsExactlyInAnyOrder(first.id(), second.id());
            assertThat(all.stream().filter(w -> w.id().equals(first.id())).findFirst().orElseThrow().sessions()).isEmpty();
            assertThat(all.stream().filter(w -> w.id().equals(second.id())).findFirst().orElseThrow().sessions()).hasSize(2);
            assertThat(all).isSortedAccordingTo(
                Comparator.comparing(Workspace::createdAt).thenComparing(Workspace::id));
        }
    }

    @Test
    void exists_reports_only_stored_workspaces() {
        Workspace saved = workspaces.save("exists", "d");

        assertThat(workspaces.exists(saved.id().toString())).isTrue();
        assertThat(workspaces.exists(UUID.randomUUID().toString())).isFalse();
        assertThat(workspaces.exists("not-a-uuid")).isFalse();
    }

    @Test
    void findById_propagates_database_failures_instead_of_returning_empty() throws Exception {
        ConnectionProvider unavailable = new ConnectionProvider() {
            @Override
            public <T> T withConnection(Function<Connection, T> work) throws SQLException {
                throw new SQLException("database is gone");
            }
        };

        WorkspaceRepository repository = new WorkspaceRepository(new JdbcTemplate(unavailable));

        assertThatThrownBy(() -> repository.findById(UUID.randomUUID().toString()))
            .isInstanceOf(JdbcException.class)
            .hasCauseInstanceOf(SQLException.class);
    }

    private UUID saveSession(String workspaceId, Instant createdAt) {
        Session session = Session.builder()
            .id(UUID.randomUUID().toString())
            .name("session")
            .workspaceId(workspaceId)
            .state(Session.State.PENDING)
            .createdAt(createdAt)
            .build();

        sessions.save(session, workspaceId).orElseThrow();
        return UUID.fromString(session.getId());
    }
}

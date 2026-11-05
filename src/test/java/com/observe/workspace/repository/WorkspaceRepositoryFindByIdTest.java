package com.observe.workspace.repository;

import com.observe.session.model.Session;
import com.observe.session.repository.SessionRepository;
import com.observe.shared.persistence.jdbc.ConnectionProvider;
import com.observe.shared.persistence.jdbc.JdbcException;
import com.observe.shared.persistence.jdbc.JdbcTemplate;
import com.observe.shared.persistence.sqlite.LiquibaseMigrator;
import com.observe.shared.persistence.sqlite.SqliteDataSource;
import com.observe.workspace.model.Workspace;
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
import java.util.function.Function;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

public class WorkspaceRepositoryFindByIdTest {

    @TempDir
    static Path tempDir;

    private static SqliteDataSource dataSource;
    private SessionRepository sessionRepository;
    private WorkspaceRepository workspaceRepository;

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
        workspaceRepository = new WorkspaceRepository(jdbc);
    }

    @Test
    void test_returns_empty_when_id_does_not_exist() {
        assertThat(workspaceRepository.findById(UUID.randomUUID().toString())).isEmpty();
    }

    @Test
    void test_returns_empty_for_malformed_uuid() {
        UUID id = UUID.randomUUID();
        Instant now = Instant.now();
        workspaceRepository.save(Workspace.of(id, "name", "description", now));

        assertThat(workspaceRepository.findById("not-a-uuid")).isEmpty();
    }

    @Test
    void test_returns_workspace_with_all_fields_and_no_sessions() {
        UUID id = UUID.randomUUID();
        Instant now = Instant.now();
        Workspace saved = workspaceRepository.save(Workspace.of(id, "name", "description", now));

        Workspace loaded = workspaceRepository.findById(saved.id().toString()).orElseThrow();

        assertThat(loaded.id()).isEqualTo(saved.id());
        assertThat(loaded.name()).isEqualTo("name");
        assertThat(loaded.description()).isEqualTo("description");
        assertThat(loaded.createdAt()).isEqualTo(saved.createdAt());
        assertThat(loaded.sessions()).isEmpty();
    }

    @Test
    void test_aggregates_all_session_rows_into_one_workspace() {
        UUID id = UUID.randomUUID();
        Instant now = Instant.now();
        Workspace saved = workspaceRepository.save(Workspace.of(id, "name", "description", now));
        String workspaceId = saved.id().toString();

        UUID earlier = saveSession(workspaceId, Instant.parse("2026-01-01T00:00:00Z"));
        UUID later = saveSession(workspaceId, Instant.parse("2026-01-02T00:00:00Z"));

        Workspace loaded = workspaceRepository.findById(workspaceId).orElseThrow();

        assertThat(loaded.sessions())
            .extracting(Workspace.SessionInfo::id)
            .containsExactly(later, earlier);
    }

    @Test
    void test_rejects_null_id() {
        assertThatThrownBy(() -> workspaceRepository.findById(null)).isInstanceOf(NullPointerException.class);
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

        sessionRepository.save(session, workspaceId).orElseThrow();
        return UUID.fromString(session.getId());
    }
}

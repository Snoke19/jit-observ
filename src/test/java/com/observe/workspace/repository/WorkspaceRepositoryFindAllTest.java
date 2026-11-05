package com.observe.workspace.repository;

import com.observe.session.model.Session;
import com.observe.session.repository.SessionRepository;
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
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

public class WorkspaceRepositoryFindAllTest {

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
    void test_returns_empty_list_when_no_workspaces_exist() {
        assertThat(workspaceRepository.findAll()).isEmpty();
    }

    @Test
    void test_groups_sessions_by_workspace_and_keeps_documented_order() {
        UUID id = UUID.randomUUID();
        Instant now = Instant.now();
        Workspace first = workspaceRepository.save(Workspace.of(id, "first", "d", now));

        id = UUID.randomUUID();
        now = Instant.now();
        Workspace second = workspaceRepository.save(Workspace.of(id, "second", "d", now));
        saveSession(second.id().toString(), Instant.parse("2026-01-01T00:00:00Z"));
        saveSession(second.id().toString(), Instant.parse("2026-01-02T00:00:00Z"));

        List<Workspace> all = workspaceRepository.findAll();

        assertThat(all).hasSize(2);
        assertThat(all).extracting(Workspace::id).containsExactlyInAnyOrder(first.id(), second.id());
        assertThat(all.stream().filter(w -> w.id().equals(first.id())).findFirst().orElseThrow().sessions()).isEmpty();
        assertThat(all.stream().filter(w -> w.id().equals(second.id())).findFirst().orElseThrow().sessions()).hasSize(2);
        assertThat(all).isSortedAccordingTo(
            Comparator.comparing(Workspace::createdAt).thenComparing(Workspace::id));
    }

    private void saveSession(String workspaceId, Instant createdAt) {
        Session session = Session.builder()
            .id(UUID.randomUUID().toString())
            .name("session")
            .workspaceId(workspaceId)
            .state(Session.State.PENDING)
            .createdAt(createdAt)
            .build();

        sessionRepository.save(session, workspaceId).orElseThrow();
    }
}

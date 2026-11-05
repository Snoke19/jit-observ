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
            statement.executeUpdate("DELETE FROM sessions");
            statement.executeUpdate("DELETE FROM workspaces");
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
        Instant now = Instant.now();

        Workspace first = workspaceRepository.save(
            Workspace.of(UUID.randomUUID(), "first", "d", now)
        );

        Workspace second = workspaceRepository.save(
            Workspace.of(UUID.randomUUID(), "second", "d", now.plusSeconds(1))
        );

        Instant earlier = Instant.parse("2026-01-01T00:00:00Z");
        Instant later = Instant.parse("2026-01-02T00:00:00Z");

        UUID earlierSessionId = saveSession(second.id().toString(), earlier);
        UUID laterSessionId = saveSession(second.id().toString(), later);

        List<Workspace> all = workspaceRepository.findAll();

        assertThat(all).hasSize(2);
        assertThat(all).extracting(Workspace::id).containsExactlyInAnyOrder(first.id(), second.id());
        Workspace firstWorkspace = all.stream().filter(w -> w.id().equals(first.id())).findFirst().orElseThrow();
        Workspace secondWorkspace = all.stream().filter(w -> w.id().equals(second.id())).findFirst().orElseThrow();
        assertThat(firstWorkspace.sessions()).isEmpty();
        assertThat(secondWorkspace.sessions()).extracting(Workspace.SessionInfo::id).containsExactly(laterSessionId, earlierSessionId);
        assertThat(all).isSortedAccordingTo(Comparator.comparing(Workspace::createdAt).thenComparing(Workspace::id));
    }

    private UUID saveSession(String workspaceId, Instant createdAt) {
        Session session = Session.builder()
            .id(UUID.randomUUID())
            .name("session")
            .workspaceId(workspaceId)
            .state(Session.State.PENDING)
            .createdAt(createdAt)
            .build();

        return sessionRepository.save(session, workspaceId).orElseThrow().getId();
    }
}

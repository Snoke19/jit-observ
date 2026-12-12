package com.observe.workspace.repository;

import com.observe.domain.session.model.Session;
import com.observe.domain.session.repository.SessionRepository;
import com.observe.domain.workspace.model.Workspace;
import com.observe.domain.workspace.model.WorkspaceSummary;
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
    void test_counts_sessions_per_workspace_and_keeps_documented_order() {
        Instant now = Instant.now();

        Workspace first = workspaceRepository.save(
            Workspace.of(UUID.randomUUID(), "first", "d", now)
        );

        Workspace second = workspaceRepository.save(
            Workspace.of(UUID.randomUUID(), "second", "d", now.plusSeconds(1))
        );

        saveSession(second.id().toString(), Instant.parse("2026-01-01T00:00:00Z"));
        saveSession(second.id().toString(), Instant.parse("2026-01-02T00:00:00Z"));

        List<WorkspaceSummary> all = workspaceRepository.findAll();

        assertThat(all).extracting(WorkspaceSummary::id).containsExactly(first.id(), second.id());
        assertThat(all).extracting(WorkspaceSummary::sessionCount).containsExactly(0, 2);
        assertThat(all).isSortedAccordingTo(Comparator.comparing(WorkspaceSummary::createdAt).thenComparing(WorkspaceSummary::id));
    }

    @Test
    void test_orders_whole_second_before_later_fractional_second() {
        Workspace wholeSecond = workspaceRepository.save(
            Workspace.of(UUID.randomUUID(), "whole", "d", Instant.parse("2026-11-05T10:00:00Z"))
        );

        Workspace fractional = workspaceRepository.save(
            Workspace.of(UUID.randomUUID(), "fractional", "d", Instant.parse("2026-11-05T10:00:00.100Z"))
        );

        assertThat(workspaceRepository.findAll())
            .extracting(WorkspaceSummary::id)
            .containsExactly(wholeSecond.id(), fractional.id());
    }

    private void saveSession(String workspaceId, Instant createdAt) {
        Session session = Session.builder()
            .id(UUID.randomUUID())
            .name("session")
            .workspaceId(workspaceId)
            .state(Session.State.PENDING)
            .createdAt(createdAt)
            .build();

        sessionRepository.save(session, workspaceId);
    }
}



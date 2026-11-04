package com.observe.workspace.repository;

import com.observe.session.model.Session;
import com.observe.session.repository.SessionRepository;
import com.observe.shared.persistence.jdbc.JdbcTemplate;
import com.observe.shared.persistence.sqlite.LiquibaseMigrator;
import com.observe.shared.persistence.sqlite.SqliteDataSource;
import com.observe.shared.persistence.sqlite.SqliteTransactionManager;
import com.observe.workspace.model.Workspace;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.sql.Connection;
import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

@DisplayName("repositories with transactions")
class RepositoryTransactionTest {

    @TempDir
    private Path tempDir;

    private SqliteDataSource dataSource;
    private SqliteTransactionManager transactions;
    private WorkspaceRepository workspaces;
    private SessionRepository sessions;

    @BeforeEach
    void setUp() throws Exception {
        dataSource = new SqliteDataSource(tempDir.resolve("test.db"));
        try (Connection connection = dataSource.openConnection()) {
            LiquibaseMigrator.migrate(connection);
        }

        transactions = new SqliteTransactionManager(dataSource);
        JdbcTemplate jdbc = new JdbcTemplate(transactions);
        workspaces = new WorkspaceRepository(jdbc);
        sessions = new SessionRepository(jdbc);
    }

    @Test
    @DisplayName("repository calls inside a transaction see its uncommitted rows; other connections do not")
    void repository_calls_share_the_transaction_connection() {
        JdbcTemplate otherConnection = new JdbcTemplate(dataSource);

        String workspaceId = transactions.execute(() -> {
            String id = workspaces.save("ws", null).id().toString();
            Session session = newSession();
            sessions.save(session, id).orElseThrow();

            assertThat(workspaces.findById(id)).isPresent();
            assertThat(sessions.findByIdAndWorkspaceId(session.getId(), id)).isPresent();
            assertThat(new WorkspaceRepository(otherConnection).findById(id)).isEmpty();
            return id;
        });

        assertThat(workspaces.findById(workspaceId)).isPresent();
        assertThat(sessions.findByWorkspaceId(workspaceId)).hasSize(1);
    }

    @Test
    @DisplayName("repository calls outside a transaction still run and commit immediately")
    void repository_calls_outside_a_transaction_commit_immediately() {
        Workspace workspace = workspaces.save("ws", null);
        String workspaceId = workspace.id().toString();
        sessions.save(newSession(), workspaceId).orElseThrow();

        assertThat(new WorkspaceRepository(new JdbcTemplate(dataSource)).findById(workspaceId)).isPresent();
        assertThat(sessions.findByWorkspaceId(workspaceId)).hasSize(1);
    }

    @Test
    @DisplayName("repository writes inside a failed transaction are rolled back")
    void repository_writes_are_rolled_back_when_the_transaction_fails() {
        Throwable thrown = catchThrowable(() -> transactions.execute(() -> {
            workspaces.save("ws", null);
            throw new IllegalStateException("boom");
        }));

        assertThat(thrown).isInstanceOf(IllegalStateException.class);
        assertThat(workspaces.findAll()).isEmpty();
    }

    private static Session newSession() {
        return Session.builder()
            .id(UUID.randomUUID().toString())
            .name("session")
            .createdAt(Instant.now())
            .state(Session.State.PENDING)
            .build();
    }
}

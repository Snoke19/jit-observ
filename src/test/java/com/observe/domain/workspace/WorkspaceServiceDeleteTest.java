package com.observe.domain.workspace;

import com.observe.domain.compiled_methods.repository.CompiledMethodRepository;
import com.observe.domain.jitlog.JitLogFormat;
import com.observe.domain.session.SessionService;
import com.observe.domain.session.SessionUploadProcessor;
import com.observe.domain.session.dto.SessionResponse;
import com.observe.domain.session.file_store.SessionFileStore;
import com.observe.domain.session.model.Session;
import com.observe.domain.session.report.SessionReportStore;
import com.observe.domain.session.repository.SessionRepository;
import com.observe.domain.session.serialization.JsonReportSerializer;
import com.observe.domain.workspace.dto.WorkspaceResponse;
import com.observe.domain.workspace.model.Workspace;
import com.observe.domain.workspace.repository.WorkspaceRepository;
import com.observe.exception.SessionNotFoundException;
import com.observe.exception.WorkspaceMissingException;
import com.observe.infrastructure.jitlog.parser.JitLogAnalyzer;
import com.observe.shared.persistence.PersistenceException;
import com.observe.shared.persistence.jdbc.JdbcTemplate;
import com.observe.shared.persistence.sqlite.LiquibaseMigrator;
import com.observe.shared.persistence.sqlite.SqliteDataSource;
import com.observe.shared.persistence.sqlite.SqliteTransactionManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.Statement;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.*;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

@DisplayName("WorkspaceService.deleteById")
class WorkspaceServiceDeleteTest {

    private static final String MINIMAL_LOG = """
        <?xml version='1.0' encoding='UTF-8'?>
        <hotspot_log version='160 1' process='1' time_ms='1791305269617'>
        <vm_version>
        <name>OpenJDK 64-Bit Server VM</name>
        </vm_version>
        </hotspot_log>
        """;

    @TempDir
    private Path tempDir;

    private SqliteDataSource dataSource;
    private SqliteTransactionManager transactions;
    private JdbcTemplate jdbc;
    private WorkspaceRepository workspaces;
    private SessionRepository sessions;
    private SessionFileStore store;
    private WorkspaceService service;

    @BeforeEach
    void setUp() throws Exception {
        dataSource = new SqliteDataSource(tempDir.resolve("test.db"));
        try (Connection connection = dataSource.openConnection()) {
            LiquibaseMigrator.migrate(connection);
        }

        transactions = new SqliteTransactionManager(dataSource);
        jdbc = new JdbcTemplate(transactions);
        workspaces = new WorkspaceRepository(jdbc);
        sessions = new SessionRepository(jdbc);
        store = mock(SessionFileStore.class);
        service = new WorkspaceService(store, transactions, workspaces);
    }

    @Test
    @DisplayName("removes the workspace and its sessions, then deletes each session's files")
    void deletes_rows_then_files() {

        UUID id = UUID.randomUUID();
        Instant now = Instant.now();
        Workspace workspace = workspaces.save(Workspace.of(id, "ws", null, now));
        String workspaceId = workspace.id().toString();
        String first = saveSession(workspaceId);
        String second = saveSession(workspaceId);

        service.deleteById(workspaceId);

        assertThat(workspaces.findById(workspaceId)).isEmpty();
        assertThat(sessions.findByIdAndWorkspaceId(first, workspaceId)).isEmpty();
        assertThat(sessions.findByIdAndWorkspaceId(second, workspaceId)).isEmpty();
        verify(store).delete(first);
        verify(store).delete(second);
        verifyNoMoreInteractions(store);
    }

    @Test
    @DisplayName("updates a workspace when its UUID path parameter is uppercase")
    void updates_workspace_with_uppercase_uuid() {
        Workspace saved = workspaces.save(Workspace.of(UUID.randomUUID(), "ws", null, Instant.now()));

        WorkspaceResponse result = service.update(saved.id().toString().toUpperCase(), "renamed", null);

        assertThat(result.id()).isEqualTo(saved.id());
        assertThat(result.name()).isEqualTo("renamed");
    }

    @Test
    @DisplayName("throws WorkspaceMissingException when the workspace does not exist")
    void update_missing_workspace_throws() {
        UUID missing = UUID.randomUUID();

        assertThatThrownBy(() -> service.update(missing.toString(), "renamed", null))
            .isInstanceOf(WorkspaceMissingException.class);
    }

    @Test
    @DisplayName("deletes a workspace when its UUID path parameter is uppercase")
    void deletes_workspace_with_uppercase_uuid() {
        Workspace saved = workspaces.save(Workspace.of(UUID.randomUUID(), "ws", null, Instant.now()));

        service.deleteById(saved.id().toString().toUpperCase());

        assertThat(workspaces.findById(saved.id().toString())).isEmpty();
    }

    @Test
    @DisplayName("session files are removed only after the workspace delete has committed")
    void files_are_removed_only_after_commit() {
        UUID id = UUID.randomUUID();
        Instant now = Instant.now();
        Workspace workspace = workspaces.save(Workspace.of(id, "ws", null, now));
        String workspaceId = workspace.id().toString();
        saveSession(workspaceId);
        saveSession(workspaceId);

        JdbcTemplate otherConnection = new JdbcTemplate(dataSource);
        List<Boolean> workspaceVisibleDuringCleanup = new ArrayList<>();
        doAnswer(invocation -> {
            workspaceVisibleDuringCleanup.add(
                otherConnection.queryForOptional(
                    "SELECT id FROM workspaces WHERE id = ?",
                    ps -> ps.setString(1, workspaceId),
                    rs -> rs.getString("id")
                ).isPresent());
            return null;
        }).when(store).delete(anyString());

        service.deleteById(workspaceId);

        assertThat(workspaceVisibleDuringCleanup).containsExactly(false, false);
    }

    @Test
    @DisplayName("a rolled-back delete leaves the workspace, its sessions and their files untouched")
    void rollback_does_not_touch_files() throws Exception {
        UUID id = UUID.randomUUID();
        Instant now = Instant.now();
        Workspace workspace = workspaces.save(Workspace.of(id, "ws", null, now));
        String workspaceId = workspace.id().toString();
        String sessionId = saveSession(workspaceId);
        try (Connection connection = dataSource.openConnection(); Statement statement = connection.createStatement()) {
            statement.execute(
                "CREATE TRIGGER fail_workspace_delete BEFORE DELETE ON workspaces "
                    + "BEGIN SELECT RAISE(ABORT, 'simulated delete failure'); END");
        }

        assertThatThrownBy(() -> service.deleteById(workspaceId)).isInstanceOf(PersistenceException.class);

        verifyNoInteractions(store);
        assertThat(workspaces.findById(workspaceId)).isPresent();
        assertThat(sessions.findByIdAndWorkspaceId(sessionId, workspaceId)).isPresent();
    }

    @Test
    @DisplayName("an unknown workspace returns false and touches no files")
    void unknown_workspace_returns_false() {
        assertThatThrownBy(() -> service.deleteById(UUID.randomUUID().toString()))
            .isInstanceOf(WorkspaceMissingException.class)
            .hasMessageContaining("Workspace not found:");

        verifyNoInteractions(store);
    }

    @Test
    @DisplayName("a racing session creation is either deleted with the workspace or rejected")
    void concurrent_session_creation_does_not_leave_an_orphan() throws Exception {
        Workspace workspace = workspaces.save(Workspace.of(UUID.randomUUID(), "racing", null, Instant.now()));
        String workspaceId = workspace.id().toString();
        SessionFileStore realStore = SessionFileStore.atPath(tempDir.resolve("race-store"));
        SessionReportStore reportStore = new SessionReportStore(realStore, new JsonReportSerializer());

        SessionUploadProcessor uploadProcessor = new SessionUploadProcessor(
            reportStore, sessions, new CompiledMethodRepository(jdbc, transactions), transactions, JitLogAnalyzer::parse
        );
        SessionService sessionService = new SessionService(reportStore, sessions, workspaces, uploadProcessor);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            Future<SessionResponse> creation = executor.submit(() -> {
                ready.countDown();
                if (!start.await(5, TimeUnit.SECONDS)) throw new IllegalStateException("timed out waiting to race");
                return sessionService.createAndUpload(workspaceId, "test1",
                    new ByteArrayInputStream(MINIMAL_LOG.getBytes(StandardCharsets.UTF_8)), "race.log",
                    JitLogFormat.HOTSPOT);
            });
            Future<?> deletion = executor.submit(() -> {
                ready.countDown();
                if (!start.await(5, TimeUnit.SECONDS)) throw new IllegalStateException("timed out waiting to race");
                service.deleteById(workspaceId);
                return null;
            });

            assertThat(ready.await(5, TimeUnit.SECONDS)).isTrue();
            start.countDown();
            try {
                creation.get(10, TimeUnit.SECONDS);
            } catch (ExecutionException e) {
                assertThat(e.getCause()).isInstanceOfAny(WorkspaceMissingException.class, SessionNotFoundException.class);
            }
            deletion.get(10, TimeUnit.SECONDS);

            assertThat(workspaces.findById(workspaceId)).isEmpty();
            assertThat(sessions.findByWorkspaceId(workspaceId)).isEmpty();
        } finally {
            start.countDown();
            realStore.close();
            executor.shutdownNow();
            assertThat(executor.awaitTermination(10, TimeUnit.SECONDS)).isTrue();
        }
    }

    private String saveSession(String workspaceId) {
        Session session = Session.builder()
            .id(UUID.randomUUID())
            .name("session")
            .createdAt(Instant.now())
            .state(Session.State.PENDING)
            .build();
        sessions.save(session, workspaceId);
        return session.getId().toString();
    }
}

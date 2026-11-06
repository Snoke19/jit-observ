package com.observe.session;

import com.observe.analysis.SessionAnalysis;
import com.observe.analysis.model.AnalysisReport;
import com.observe.analysis.model.ParserInfo;
import com.observe.exception.*;
import com.observe.session.dto.SessionResponse;
import com.observe.session.dto.SessionSummaryResponse;
import com.observe.session.file_store.FileSlot;
import com.observe.session.file_store.SessionFileStore;
import com.observe.session.model.Session;
import com.observe.session.repository.SessionRepository;
import com.observe.session.serialization.ReportSerializer;
import com.observe.shared.persistence.jdbc.JdbcException;
import com.observe.shared.persistence.jdbc.JdbcTemplate;
import com.observe.shared.persistence.sqlite.LiquibaseMigrator;
import com.observe.shared.persistence.sqlite.SqliteDataSource;
import com.observe.shared.persistence.sqlite.SqliteTransactionManager;
import com.observe.workspace.WorkspaceService;
import com.observe.workspace.model.Workspace;
import com.observe.workspace.repository.WorkspaceRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.MockedStatic;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.Statement;
import java.time.Instant;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.*;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mockStatic;

@DisplayName("SessionService workspace ownership")
class SessionServiceOwnershipTest {

    @TempDir
    private Path tempDir;

    private SessionRepository sessions;
    private WorkspaceRepository workspaces;
    private SqliteTransactionManager transactions;
    private SqliteDataSource dataSource;
    private SessionFileStore store;
    private RecordingSerializer serializer;
    private SessionService service;

    private String workspaceA;
    private String workspaceB;

    private static final byte[] MINIMAL_LOG = """
        <?xml version='1.0' encoding='UTF-8'?>
        <hotspot_log version='160 1' process='1' time_ms='1791305269617'>
        <vm_version>
        <name>OpenJDK 64-Bit Server VM</name>
        </vm_version>
        </hotspot_log>
        """.getBytes(StandardCharsets.UTF_8);

    private static final class RecordingSerializer implements ReportSerializer {
        int writes;
        int reads;
        boolean failWritesWithRuntimeException;
        boolean failWritesWithIOException;

        @Override
        public void write(AnalysisReport report, OutputStream out) throws IOException {
            writes++;
            if (failWritesWithRuntimeException) {
                throw new IllegalStateException("simulated serializer failure");
            }
            if (failWritesWithIOException) {
                throw new IOException("simulated storage failure");
            }
            out.write(1);
        }

        @Override
        public AnalysisReport read(InputStream in) {
            reads++;
            return new AnalysisReport(new ParserInfo());
        }
    }

    private Session newPendingSession() {
        return Session.builder()
            .id(UUID.randomUUID())
            .name("session")
            .createdAt(Instant.now())
            .state(Session.State.PENDING)
            .build();
    }

    @BeforeEach
    void setUp() throws Exception {
        dataSource = new SqliteDataSource(tempDir.resolve("test.db"));
        try (Connection connection = dataSource.openConnection()) {
            LiquibaseMigrator.migrate(connection);
        }

        transactions = new SqliteTransactionManager(dataSource);
        JdbcTemplate jdbc = new JdbcTemplate(transactions);
        sessions = new SessionRepository(jdbc);
        workspaces = new WorkspaceRepository(jdbc);
        store = SessionFileStore.atPath(tempDir.resolve("store"));
        serializer = new RecordingSerializer();
        service = new SessionService(
            serializer,
            sessions,
            store,
            workspaces
        );

        workspaceA = saveWorkspace("workspace-a");
        workspaceB = saveWorkspace("workspace-b");
    }

    private String saveWorkspace(String name) {
        UUID id = UUID.randomUUID();
        Instant now = Instant.now();
        Workspace workspace = workspaces.save(Workspace.of(id, name, null, now));
        return workspace.id().toString();
    }

    @AfterEach
    void tearDown() {
        store.close();
    }

    @Test
    @DisplayName("creating a session validates the workspace and persists it in one transaction")
    void test_create_session_for_existing_workspace() {
        Session created = service.create(workspaceA).orElseThrow();

        assertThat(created.getWorkspaceId()).isEqualTo(workspaceA);
        assertThat(created.getState()).isEqualTo(Session.State.PENDING);

        Session loaded = sessions.findByIdAndWorkspaceId(created.getId().toString(), workspaceA).orElseThrow();
        assertThat(loaded.getState()).isEqualTo(Session.State.PENDING);
    }

    @Test
    @DisplayName("session operations accept uppercase workspace and session UUIDs")
    void accepts_uppercase_uuids() {
        String upperWorkspaceId = workspaceA.toUpperCase();
        Session created = service.create(upperWorkspaceId).orElseThrow();
        String sessionId = created.getId().toString();
        String upperSessionId = sessionId.toUpperCase();

        assertThat(created.getWorkspaceId()).isEqualTo(workspaceA);
        assertThat(service.find(upperSessionId, upperWorkspaceId)).isPresent();
        assertThat(service.findSummariesByWorkspaceId(upperWorkspaceId))
            .extracting(SessionSummaryResponse::id)
            .contains(sessionId);
        assertThat(service.delete(upperSessionId, upperWorkspaceId)).isTrue();
        assertThat(sessions.findByIdAndWorkspaceId(sessionId, workspaceA)).isEmpty();
    }

    @Test
    @DisplayName("creating a session for an unknown workspace returns empty")
    void test_create_session_for_unknown_workspace_returns_empty() {
        assertThat(service.create(UUID.randomUUID().toString())).isEmpty();
    }

    @Test
    @DisplayName("creating a session rethrows database failures that are not foreign-key violations")
    void test_create_session_rethrows_unexpected_database_failure() throws Exception {
        try (Connection connection = dataSource.openConnection(); Statement statement = connection.createStatement()) {
            statement.execute(
                "CREATE TRIGGER fail_session_insert BEFORE INSERT ON sessions "
                    + "BEGIN SELECT RAISE(ABORT, 'simulated database failure'); END");
        }

        assertThatThrownBy(() -> service.create(workspaceA))
            .isInstanceOf(JdbcException.class)
            .hasMessageContaining("SQL update failed");
    }

    @Test
    @DisplayName("upload to a session of another workspace returns 404 without touching the session")
    void test_upload_to_foreign_session_is_rejected() {
        Session session = savePendingSession(workspaceA);

        assertThatThrownBy(() -> service.uploadLog(workspaceB, session.getId().toString(), new ByteArrayInputStream(new byte[0]), "evil.log"))
            .isInstanceOf(SessionMissingException.class)
            .extracting(e -> ((SessionMissingException) e).getSessionId())
            .isEqualTo(session.getId().toString());

        assertThat(serializer.reads).isZero();
        assertThat(serializer.writes).isZero();
        assertThat(sessions.findByIdAndWorkspaceId(session.getId().toString(), workspaceA).orElseThrow().getState()).isEqualTo(Session.State.PENDING);
    }

    @Test
    @DisplayName("upload to a session of the owning workspace passes the ownership check")
    void test_upload_to_own_session_passes_ownership() {
        Session session = savePendingSession(workspaceA);
        sessions.update(Session.builder()
            .id(UUID.fromString(session.getId().toString()))
            .name(session.getName())
            .createdAt(session.getCreatedAt())
            .state(Session.State.DONE)
            .status(Session.Status.OK)
            .build()).orElseThrow();

        assertThatThrownBy(() -> service.uploadLog(workspaceA, session.getId().toString(), new ByteArrayInputStream(new byte[0]), "x.log"))
            .isInstanceOf(NotPendingException.class)
            .extracting(e -> ((NotPendingException) e).getState())
            .isEqualTo(Session.State.DONE);
    }

    @Test
    @DisplayName("upload to an unknown workspace returns workspace 404")
    void test_upload_to_unknown_workspace_is_rejected() {
        Session session = savePendingSession(workspaceA);
        String unknownWorkspace = UUID.randomUUID().toString();

        assertThatThrownBy(() -> service.uploadLog(unknownWorkspace, session.getId().toString(), new ByteArrayInputStream(new byte[0]), "x.log"))
            .isInstanceOf(WorkspaceMissingException.class)
            .extracting(e -> ((WorkspaceMissingException) e).getWorkspaceId())
            .isEqualTo(unknownWorkspace);
    }

    @Test
    @DisplayName("unreadable upload marks the session FAILED and a later upload retries it")
    void test_failed_upload_can_be_retried() throws IOException {
        Session session = savePendingSession(workspaceA);
        try (InputStream broken = new InputStream() {
            @Override
            public int read() throws IOException {
                throw new IOException("broken pipe");
            }
        }) {
            assertThatThrownBy(() -> service.uploadLog(workspaceA, session.getId().toString(), broken, "x.log"))
                .isInstanceOf(StorageFailedException.class)
                .extracting(e -> ((StorageFailedException) e).getSessionId())
                .isEqualTo(session.getId().toString());
        }

        Session failedRow = sessions.findByIdAndWorkspaceId(session.getId().toString(), workspaceA).orElseThrow();
        assertThat(failedRow.getState()).isEqualTo(Session.State.FAILED);
        assertThat(failedRow.getStatus()).isEqualTo(Session.Status.ERROR);

        SessionResponse retried = service.uploadLog(workspaceA, session.getId().toString(), new ByteArrayInputStream(new byte[0]), "y.log");

        assertThat(retried).isNotNull();
        assertThat(retried.id()).isEqualTo(session.getId().toString());
        assertThat(sessions.findByIdAndWorkspaceId(session.getId().toString(), workspaceA).orElseThrow().getState()).isEqualTo(Session.State.DONE);
    }

    @Test
    void failedStagingRemovesTemporaryInput() throws IOException {
        Path uploads = SessionService.temporaryUploadDirectory();
        Files.createDirectories(uploads);
        Set<Path> before;
        try (var paths = Files.list(uploads)) {
            before = paths.collect(Collectors.toSet());
        }
        Session session = savePendingSession(workspaceA);
        try (InputStream broken = new InputStream() {
            @Override
            public int read() throws IOException {
                throw new IOException("broken upload");
            }
        }) {
            assertThatThrownBy(() -> service.uploadLog(workspaceA, session.getId().toString(), broken, "broken.log"))
                .isInstanceOf(StorageFailedException.class);
        }
        try (var paths = Files.list(uploads)) {
            assertThat(paths.collect(Collectors.toSet())).isEqualTo(before);
        }
    }

    @Test
    void reportWriteFailureIsStorageFailureAndCanBeRetried() {
        Session session = savePendingSession(workspaceA);
        serializer.failWritesWithIOException = true;

        assertThatThrownBy(() -> service.uploadLog(workspaceA, session.getId().toString(), new ByteArrayInputStream(MINIMAL_LOG), "test.log"))
            .isInstanceOf(StorageFailedException.class)
            .extracting(e -> ((StorageFailedException) e).getSessionId())
            .isEqualTo(session.getId().toString());

        Session failedRow = sessions.findByIdAndWorkspaceId(session.getId().toString(), workspaceA).orElseThrow();
        assertThat(failedRow.getState()).isEqualTo(Session.State.FAILED);
        assertThat(failedRow.getStatus()).isEqualTo(Session.Status.ERROR);
        assertThat(store.root().resolve(session.getId().toString())).doesNotExist();

        serializer.failWritesWithIOException = false;
        Session persistedSession = sessions.findByIdAndWorkspaceId(session.getId().toString(), workspaceA).orElseThrow();
        SessionResponse retried = service.uploadLog(workspaceA, session.getId().toString(), new ByteArrayInputStream(MINIMAL_LOG), "test.log");
        assertThat(retried).isNotNull();
        assertThat(retried.id()).isEqualTo(session.getId().toString());
        assertThat(retried.workspaceId()).isEqualTo(workspaceA);
        assertThat(retried.createdAt()).isEqualTo(persistedSession.getCreatedAt().toString());
        assertThat(retried.reportSize()).isEqualTo(1L);

        Session completed = sessions.findByIdAndWorkspaceId(session.getId().toString(), workspaceA).orElseThrow();
        assertThat(completed.getState()).isEqualTo(Session.State.DONE);
        assertThat(completed.getWorkspaceId()).isEqualTo(workspaceA);
        assertThat(completed.getCreatedAt()).isEqualTo(persistedSession.getCreatedAt());
        assertThat(completed.getReportFileSize()).isEqualTo(1L);
    }

    @Test
    void parseFailureRemainsInvalidLogAndCanBeRetried() {
        Session session = savePendingSession(workspaceA);
        try (MockedStatic<SessionAnalysis> analysis = mockStatic(SessionAnalysis.class)) {
            analysis.when(() -> SessionAnalysis.parse(anyString(), anyString(), any(Path.class)))
                .thenThrow(new SessionParseException("invalid log"));

            assertThatThrownBy(() -> service.uploadLog(workspaceA, session.getId().toString(), new ByteArrayInputStream(MINIMAL_LOG), "test.log"))
                .isInstanceOf(InvalidLogFileException.class)
                .satisfies(e -> {
                    InvalidLogFileException ex = (InvalidLogFileException) e;
                    assertThat(ex.getSessionId()).isEqualTo(session.getId().toString());
                    assertThat(ex.getReason()).isEqualTo("invalid log");
                });
        }

        Session failedRow = sessions.findByIdAndWorkspaceId(session.getId().toString(), workspaceA).orElseThrow();
        assertThat(failedRow.getState()).isEqualTo(Session.State.FAILED);
        assertThat(failedRow.getStatus()).isEqualTo(Session.Status.ERROR);
        SessionResponse retried = service.uploadLog(workspaceA, session.getId().toString(), new ByteArrayInputStream(MINIMAL_LOG), "test.log");
        assertThat(retried).isNotNull();
        assertThat(retried.id()).isEqualTo(session.getId().toString());
    }

    @Test
    void parserReadIOExceptionIsAStorageFailure() {
        Session session = savePendingSession(workspaceA);

        try (MockedStatic<SessionAnalysis> analysis = mockStatic(SessionAnalysis.class)) {
            analysis.when(() -> SessionAnalysis.parse(anyString(), anyString(), any(Path.class)))
                .thenThrow(new SessionParseException("parser failed", new IOException("disk error")));
            assertThatThrownBy(() -> service.uploadLog(workspaceA, session.getId().toString(), new ByteArrayInputStream(MINIMAL_LOG), "test.log"))
                .isInstanceOf(StorageFailedException.class)
                .extracting(e -> ((StorageFailedException) e).getSessionId())
                .isEqualTo(session.getId().toString());
        }

        assertThat(sessions.findByIdAndWorkspaceId(session.getId().toString(), workspaceA).orElseThrow().getState())
            .isEqualTo(Session.State.FAILED);
    }

    @Test
    @DisplayName("unexpected failure after claim marks the session FAILED instead of leaving it RUNNING")
    void test_unexpected_failure_marks_claimed_session_failed() {
        Session session = savePendingSession(workspaceA);
        serializer.failWritesWithRuntimeException = true;

        assertThatThrownBy(() -> service.uploadLog(workspaceA, session.getId().toString(),
            new ByteArrayInputStream(new byte[0]), "x.log"))
            .isInstanceOf(IllegalStateException.class);

        Session row = sessions.findByIdAndWorkspaceId(session.getId().toString(), workspaceA).orElseThrow();
        assertThat(row.getState()).isEqualTo(Session.State.FAILED);
        assertThat(row.getStatus()).isEqualTo(Session.Status.ERROR);
    }

    @Test
    @DisplayName("a concurrent upload on a RUNNING session is rejected without waiting for the parse")
    void test_concurrent_upload_is_rejected_while_running() throws Exception {
        Session session = savePendingSession(workspaceA);

        CountDownLatch copyStarted = new CountDownLatch(1);
        CountDownLatch releaseCopy = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(2);

        try (InputStream blocking = new InputStream() {
            private final InputStream delegate = new ByteArrayInputStream(MINIMAL_LOG);
            private boolean started;

            @Override
            public int read() throws IOException {
                if (!started) {
                    started = true;
                    copyStarted.countDown();

                    try {
                        if (!releaseCopy.await(5, TimeUnit.SECONDS)) {
                            throw new IOException("timed out waiting to continue");
                        }
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                        throw new IOException("interrupted", e);
                    }
                }
                return delegate.read();
            }
        }) {
            Future<SessionResponse> first = executor.submit(
                () -> service.uploadLog(workspaceA, session.getId().toString(), blocking, "first.log")
            );

            assertThat(copyStarted.await(5, TimeUnit.SECONDS)).isTrue();

            Future<SessionResponse> second = executor.submit(
                () -> service.uploadLog(workspaceA, session.getId().toString(), new ByteArrayInputStream(MINIMAL_LOG), "second.log")
            );

            assertThatThrownBy(() -> second.get(5, TimeUnit.SECONDS))
                .isInstanceOf(ExecutionException.class)
                .hasCauseInstanceOf(NotPendingException.class)
                .satisfies(e -> {
                    NotPendingException cause = (NotPendingException) e.getCause();
                    assertThat(cause.getState()).isEqualTo(Session.State.RUNNING);
                });

            releaseCopy.countDown();

            SessionResponse firstResult = first.get(10, TimeUnit.SECONDS);
            assertThat(firstResult).isNotNull();
            assertThat(firstResult.id()).isEqualTo(session.getId().toString());

            Session completed = sessions.findByIdAndWorkspaceId(session.getId().toString(), workspaceA).orElseThrow();
            Path reportFile = store.find(session.getId().toString(), FileSlot.REPORT).orElseThrow();
            assertThat(completed.getState()).isEqualTo(Session.State.DONE);
            assertThat(completed.getReportFileSize()).isEqualTo(Files.size(reportFile));
            assertThat(serializer.writes).isEqualTo(1);
        } finally {
            releaseCopy.countDown();
            executor.shutdownNow();
            assertThat(executor.awaitTermination(10, TimeUnit.SECONDS)).isTrue();
        }
    }

    @Test
    @DisplayName("parser-info of another workspace returns empty without reading the report")
    void test_parser_info_of_foreign_session_is_rejected() throws IOException {
        Session session = savePendingSession(workspaceA);
        store.write(
            session.getId().toString(),
            FileSlot.REPORT,
            out -> serializer.write(new AnalysisReport(new ParserInfo()), out)
        );

        Session done = sessions.update(Session.builder()
            .id(UUID.fromString(session.getId().toString()))
            .name(session.getName())
            .createdAt(session.getCreatedAt())
            .state(Session.State.DONE)
            .status(Session.Status.OK)
            .workspaceId(workspaceA)
            .build()).orElseThrow();
        assertThat(service.findReportParserInfo(done)).isPresent();
        int readsAfterOwnedAccess = serializer.reads;

        assertThat(service.find(session.getId().toString(), workspaceB)).isEmpty();
        assertThat(serializer.reads).isEqualTo(readsAfterOwnedAccess);
    }

    @Test
    void nonDoneSessionsNeverReadStaleReports() throws IOException {
        Session session = savePendingSession(workspaceA);
        store.write(
            session.getId().toString(),
            FileSlot.REPORT,
            out -> serializer.write(new AnalysisReport(new ParserInfo()), out)
        );
        for (Session.State state : new Session.State[]{Session.State.PENDING, Session.State.RUNNING, Session.State.FAILED}) {
            Session current = sessions.update(Session.builder()
                .id(UUID.fromString(session.getId().toString()))
                .name(session.getName())
                .createdAt(session.getCreatedAt())
                .state(state)
                .build()).orElseThrow();
            assertThat(service.findReportParserInfo(current)).isEmpty();
        }
        assertThat(serializer.reads).isZero();
    }

    @Test
    @DisplayName("deleting a session removes its database row and its filesystem data")
    void test_delete_removes_row_and_files() throws IOException {
        Session session = savePendingSession(workspaceA);
        store.write(
            session.getId().toString(),
            FileSlot.REPORT,
            out -> serializer.write(new AnalysisReport(new ParserInfo()), out)
        );
        assertThat(store.find(session.getId().toString(), FileSlot.REPORT)).isPresent();

        service.delete(session.getId().toString(), workspaceA);

        assertThat(sessions.findByIdAndWorkspaceId(session.getId().toString(), workspaceA)).isEmpty();
        assertThat(store.find(session.getId().toString(), FileSlot.REPORT)).isEmpty();
        assertThat(Files.exists(store.root().resolve(session.getId().toString()))).isFalse();
    }

    @Test
    @DisplayName("deleting a session without filesystem data succeeds")
    void test_delete_without_files_succeeds() {
        Session session = savePendingSession(workspaceA);

        service.delete(session.getId().toString(), workspaceA);

        assertThat(sessions.findByIdAndWorkspaceId(session.getId().toString(), workspaceA)).isEmpty();
    }

    @Test
    @DisplayName("deleting a session of another workspace touches neither row nor files")
    void test_delete_of_foreign_session_touches_nothing() throws IOException {
        Session session = savePendingSession(workspaceA);
        store.write(
            session.getId().toString(),
            FileSlot.REPORT,
            out -> serializer.write(new AnalysisReport(new ParserInfo()), out)
        );

        service.delete(session.getId().toString(), workspaceB);

        assertThat(sessions.findByIdAndWorkspaceId(session.getId().toString(), workspaceA)).isPresent();
        assertThat(store.find(session.getId().toString(), FileSlot.REPORT)).isPresent();
    }

    @Test
    @DisplayName("deleting a workspace removes its sessions rows and all their files")
    void test_workspace_delete_removes_rows_and_files() throws IOException {
        WorkspaceService workspaceService = new WorkspaceService(store, transactions, workspaces);

        Session first = savePendingSession(workspaceA);
        Session second = savePendingSession(workspaceA);
        Session other = savePendingSession(workspaceB);
        store.write(first.getId().toString(), FileSlot.REPORT, out -> serializer.write(new AnalysisReport(new ParserInfo()), out));
        store.write(second.getId().toString(), FileSlot.REPORT, out -> serializer.write(new AnalysisReport(new ParserInfo()), out));
        store.write(other.getId().toString(), FileSlot.REPORT, out -> serializer.write(new AnalysisReport(new ParserInfo()), out));

        workspaceService.deleteById(workspaceA);

        assertThat(workspaces.findById(workspaceA)).isEmpty();
        assertThat(sessions.findByIdAndWorkspaceId(first.getId().toString(), workspaceA)).isEmpty();
        assertThat(sessions.findByIdAndWorkspaceId(second.getId().toString(), workspaceA)).isEmpty();
        assertThat(store.find(first.getId().toString(), FileSlot.REPORT)).isEmpty();
        assertThat(store.find(second.getId().toString(), FileSlot.REPORT)).isEmpty();
        assertThat(Files.exists(store.root().resolve(first.getId().toString()))).isFalse();
        assertThat(Files.exists(store.root().resolve(second.getId().toString()))).isFalse();

        assertThat(workspaces.findById(workspaceB)).isPresent();
        assertThat(sessions.findByIdAndWorkspaceId(other.getId().toString(), workspaceB)).isPresent();
        assertThat(store.find(other.getId().toString(), FileSlot.REPORT)).isPresent();
    }

    @Test
    @DisplayName("deleting a workspace without sessions succeeds")
    void test_workspace_delete_without_sessions_succeeds() {
        WorkspaceService workspaceService = new WorkspaceService(store, transactions, workspaces);

        workspaceService.deleteById(workspaceA);

        assertThat(workspaces.findById(workspaceA)).isEmpty();
        assertThat(workspaces.findById(workspaceB)).isPresent();
    }

    @Test
    @DisplayName("deleting an unknown workspace returns false")
    void test_workspace_delete_unknown_returns_false() {
        WorkspaceService workspaceService = new WorkspaceService(store, transactions, workspaces);

        assertThatThrownBy(() -> workspaceService.deleteById(UUID.randomUUID().toString()))
            .isInstanceOf(WorkspaceMissingException.class)
            .hasMessageContaining("Workspace not found:");
    }

    private Session savePendingSession(String workspaceId) {
        Session session = newPendingSession();
        sessions.save(session, workspaceId).orElseThrow();
        return session;
    }
}

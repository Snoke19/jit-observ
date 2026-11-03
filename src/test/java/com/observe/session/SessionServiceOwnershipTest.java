package com.observe.session;

import com.observe.analysis.SessionAnalysis;
import com.observe.analysis.model.AnalysisReport;
import com.observe.analysis.model.ParserInfo;
import com.observe.exception.SessionParseException;
import com.observe.session.model.Session;
import com.observe.session.repository.SessionRepository;
import com.observe.shared.persistence.sqlite.LiquibaseMigrator;
import com.observe.shared.persistence.sqlite.SqliteDataSource;
import com.observe.shared.persistence.sqlite.statement.JdbcTemplate;
import com.observe.workspace.WorkspaceService;
import com.observe.workspace.file_store.FileSlot;
import com.observe.workspace.file_store.WorkspaceFileStore;
import com.observe.workspace.file_store.serialization.ReportSerializer;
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
import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.*;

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
    private WorkspaceFileStore store;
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
            .id(UUID.randomUUID().toString())
            .name("session")
            .createdAt(Instant.now())
            .state(Session.State.PENDING)
            .build();
    }

    @BeforeEach
    void setUp() throws Exception {
        SqliteDataSource dataSource = new SqliteDataSource(tempDir.resolve("test.db"));
        try (Connection connection = dataSource.openConnection()) {
            LiquibaseMigrator.migrate(connection);
        }

        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        sessions = new SessionRepository(jdbc);
        workspaces = new WorkspaceRepository(jdbc, sessions);
        store = WorkspaceFileStore.atPath(tempDir.resolve("store"));
        serializer = new RecordingSerializer();
        service = new SessionService(store, serializer, sessions, workspaces);

        workspaceA = saveWorkspace("workspace-a");
        workspaceB = saveWorkspace("workspace-b");
    }

    @AfterEach
    void tearDown() {
        store.close();
    }

    private String saveWorkspace(String name) {
        Workspace workspace = workspaces.save(name, null).orElseThrow();
        return workspace.id().toString();
    }

    private Session savePendingSession(String workspaceId) {
        Session session = newPendingSession();
        sessions.save(session, workspaceId).orElseThrow();
        return session;
    }

    @Test
    @DisplayName("upload to a session of another workspace returns 404 without touching the session")
    void test_upload_to_foreign_session_is_rejected() {
        Session session = savePendingSession(workspaceA);

        UploadResult result = service.upload(workspaceB, session.getId(), new ByteArrayInputStream(new byte[0]), "evil.log");

        assertThat(result).isInstanceOf(UploadResult.SessionMissing.class);
        assertThat(serializer.reads).isZero();
        assertThat(serializer.writes).isZero();
        assertThat(sessions.findByIdAndWorkspaceId(session.getId(), workspaceA).orElseThrow().getState()).isEqualTo(Session.State.PENDING);
    }

    @Test
    @DisplayName("upload to a session of the owning workspace passes the ownership check")
    void test_upload_to_own_session_passes_ownership() {
        Session session = savePendingSession(workspaceA);
        sessions.update(session.toBuilder().state(Session.State.DONE).status(Session.Status.OK).build()).orElseThrow();

        UploadResult result = service.upload(workspaceA, session.getId(), new ByteArrayInputStream(new byte[0]), "x.log");

        assertThat(result).isInstanceOf(UploadResult.NotPending.class);
    }

    @Test
    @DisplayName("upload to an unknown workspace returns workspace 404")
    void test_upload_to_unknown_workspace_is_rejected() {
        Session session = savePendingSession(workspaceA);

        UploadResult result = service.upload(UUID.randomUUID().toString(), session.getId(), new ByteArrayInputStream(new byte[0]), "x.log");

        assertThat(result).isInstanceOf(UploadResult.WorkspaceMissing.class);
    }

    @Test
    @DisplayName("unreadable upload marks the session FAILED and a later upload retries it")
    void test_failed_upload_can_be_retried() {
        Session session = savePendingSession(workspaceA);
        java.io.InputStream broken = new java.io.InputStream() {
            @Override
            public int read() throws java.io.IOException {
                throw new java.io.IOException("broken pipe");
            }
        };

        UploadResult failed = service.upload(workspaceA, session.getId(), broken, "x.log");

        assertThat(failed).isInstanceOf(UploadResult.StorageFailed.class);
        Session failedRow = sessions.findByIdAndWorkspaceId(session.getId(), workspaceA).orElseThrow();
        assertThat(failedRow.getState()).isEqualTo(Session.State.FAILED);
        assertThat(failedRow.getStatus()).isEqualTo(Session.Status.ERROR);

        UploadResult retried = service.upload(workspaceA, session.getId(), new ByteArrayInputStream(new byte[0]), "y.log");

        assertThat(retried).isInstanceOf(UploadResult.Accepted.class);
        assertThat(sessions.findByIdAndWorkspaceId(session.getId(), workspaceA).orElseThrow().getState()).isEqualTo(Session.State.DONE);
    }

    @Test
    void failedStagingRemovesTemporaryInput() throws IOException {
        Path uploads = SessionService.uploadDirectory();
        Files.createDirectories(uploads);
        java.util.Set<Path> before;
        try (var paths = Files.list(uploads)) {
            before = paths.collect(java.util.stream.Collectors.toSet());
        }
        Session session = savePendingSession(workspaceA);
        InputStream broken = new InputStream() {
            @Override
            public int read() throws IOException {
                throw new IOException("broken upload");
            }
        };
        assertThat(service.upload(workspaceA, session.getId(), broken, "broken.log"))
            .isInstanceOf(UploadResult.StorageFailed.class);
        try (var paths = Files.list(uploads)) {
            assertThat(paths.collect(java.util.stream.Collectors.toSet())).isEqualTo(before);
        }
    }

    @Test
    void reportWriteFailureIsStorageFailureAndCanBeRetried() {
        Session session = savePendingSession(workspaceA);
        serializer.failWritesWithIOException = true;

        UploadResult failed = service.upload(workspaceA, session.getId(), new ByteArrayInputStream(MINIMAL_LOG), "test.log");

        assertThat(failed).isInstanceOf(UploadResult.StorageFailed.class);
        Session failedRow = sessions.findByIdAndWorkspaceId(session.getId(), workspaceA).orElseThrow();
        assertThat(failedRow.getState()).isEqualTo(Session.State.FAILED);
        assertThat(failedRow.getStatus()).isEqualTo(Session.Status.ERROR);
        assertThat(store.root().resolve(session.getId())).doesNotExist();

        serializer.failWritesWithIOException = false;
        assertThat(service.upload(workspaceA, session.getId(), new ByteArrayInputStream(MINIMAL_LOG), "test.log"))
            .isInstanceOf(UploadResult.Accepted.class);
        assertThat(sessions.findByIdAndWorkspaceId(session.getId(), workspaceA).orElseThrow().getState())
            .isEqualTo(Session.State.DONE);
    }

    @Test
    void parseFailureRemainsInvalidLogAndCanBeRetried() {
        Session session = savePendingSession(workspaceA);
        try (MockedStatic<SessionAnalysis> analysis = mockStatic(SessionAnalysis.class)) {
            analysis.when(() -> SessionAnalysis.parse(anyString(), anyString(), any(Path.class)))
                .thenThrow(new SessionParseException("invalid log"));

            UploadResult result = service.upload(workspaceA, session.getId(), new ByteArrayInputStream(MINIMAL_LOG), "test.log");
            assertThat(result).isInstanceOf(UploadResult.InvalidLog.class);
            assertThat(((UploadResult.InvalidLog) result).reason()).isEqualTo("invalid log");
        }

        Session failedRow = sessions.findByIdAndWorkspaceId(session.getId(), workspaceA).orElseThrow();
        assertThat(failedRow.getState()).isEqualTo(Session.State.FAILED);
        assertThat(failedRow.getStatus()).isEqualTo(Session.Status.ERROR);
        assertThat(service.upload(workspaceA, session.getId(), new ByteArrayInputStream(MINIMAL_LOG), "test.log"))
            .isInstanceOf(UploadResult.Accepted.class);
    }

    @Test
    void parserReadIOExceptionIsAStorageFailure() {
        Session session = savePendingSession(workspaceA);
        try (MockedStatic<SessionAnalysis> analysis = mockStatic(SessionAnalysis.class)) {
            analysis.when(() -> SessionAnalysis.parse(anyString(), anyString(), any(Path.class)))
                .thenThrow(new SessionParseException("parser failed", new IOException("disk error")));
            assertThat(service.upload(workspaceA, session.getId(), new ByteArrayInputStream(MINIMAL_LOG), "test.log"))
                .isInstanceOf(UploadResult.StorageFailed.class);
        }
        assertThat(sessions.findByIdAndWorkspaceId(session.getId(), workspaceA).orElseThrow().getState())
            .isEqualTo(Session.State.FAILED);
    }

    @Test
    @DisplayName("unexpected failure after claim marks the session FAILED instead of leaving it RUNNING")
    void test_unexpected_failure_marks_claimed_session_failed() {
        Session session = savePendingSession(workspaceA);
        serializer.failWritesWithRuntimeException = true;

        assertThatThrownBy(() -> service.upload(workspaceA, session.getId(),
            new ByteArrayInputStream(new byte[0]), "x.log"))
            .isInstanceOf(IllegalStateException.class);

        Session row = sessions.findByIdAndWorkspaceId(session.getId(), workspaceA).orElseThrow();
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
            Future<UploadResult> first = executor.submit(
                () -> service.upload(workspaceA, session.getId(), blocking, "first.log")
            );

            assertThat(copyStarted.await(5, TimeUnit.SECONDS)).isTrue();

            Future<UploadResult> second = executor.submit(
                () -> service.upload(workspaceA, session.getId(), new ByteArrayInputStream(MINIMAL_LOG), "second.log")
            );

            releaseCopy.countDown();

            assertThat(first.get(10, TimeUnit.SECONDS)).isInstanceOf(UploadResult.Accepted.class);
            UploadResult secondResult = second.get(10, TimeUnit.SECONDS);
            assertThat(secondResult).isInstanceOf(UploadResult.NotPending.class);
            assertThat(((UploadResult.NotPending) secondResult).state()).isEqualTo(Session.State.RUNNING);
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
        store.save(session.getId(), FileSlot.REPORT, serializer, new AnalysisReport(new ParserInfo()));

        Session done = sessions.update(session.toBuilder().state(Session.State.DONE).status(Session.Status.OK).build()).orElseThrow();
        assertThat(service.findReportParserInfo(done)).isPresent();
        int readsAfterOwnedAccess = serializer.reads;

        assertThat(service.findByIdAndWorkspaceId(session.getId(), workspaceB)).isEmpty();
        assertThat(serializer.reads).isEqualTo(readsAfterOwnedAccess);
    }

    @Test
    void nonDoneSessionsNeverReadStaleReports() throws IOException {
        Session session = savePendingSession(workspaceA);
        store.save(session.getId(), FileSlot.REPORT, serializer, new AnalysisReport(new ParserInfo()));
        for (Session.State state : new Session.State[]{Session.State.PENDING, Session.State.RUNNING, Session.State.FAILED}) {
            Session current = sessions.update(session.toBuilder().state(state).build()).orElseThrow();
            assertThat(service.findReportParserInfo(current)).isEmpty();
        }
        assertThat(serializer.reads).isZero();
    }

    @Test
    @DisplayName("deleting a session removes its database row and its filesystem data")
    void test_delete_removes_row_and_files() throws IOException {
        Session session = savePendingSession(workspaceA);
        store.save(session.getId(), FileSlot.REPORT, serializer, new AnalysisReport(new ParserInfo()));
        assertThat(store.find(session.getId(), FileSlot.REPORT)).isPresent();

        service.deleteByIdAndWorkspaceId(session.getId(), workspaceA);

        assertThat(sessions.findByIdAndWorkspaceId(session.getId(), workspaceA)).isEmpty();
        assertThat(store.find(session.getId(), FileSlot.REPORT)).isEmpty();
        assertThat(Files.exists(store.root().resolve(session.getId()))).isFalse();
    }

    @Test
    @DisplayName("deleting a session without filesystem data succeeds")
    void test_delete_without_files_succeeds() {
        Session session = savePendingSession(workspaceA);

        service.deleteByIdAndWorkspaceId(session.getId(), workspaceA);

        assertThat(sessions.findByIdAndWorkspaceId(session.getId(), workspaceA)).isEmpty();
    }

    @Test
    @DisplayName("deleting a session of another workspace touches neither row nor files")
    void test_delete_of_foreign_session_touches_nothing() throws IOException {
        Session session = savePendingSession(workspaceA);
        store.save(session.getId(), FileSlot.REPORT, serializer, new AnalysisReport(new ParserInfo()));

        service.deleteByIdAndWorkspaceId(session.getId(), workspaceB);

        assertThat(sessions.findByIdAndWorkspaceId(session.getId(), workspaceA)).isPresent();
        assertThat(store.find(session.getId(), FileSlot.REPORT)).isPresent();
    }

    @Test
    @DisplayName("deleting a workspace removes its sessions rows and all their files")
    void test_workspace_delete_removes_rows_and_files() throws IOException {
        WorkspaceService workspaceService = new WorkspaceService(workspaces, store);

        Session first = savePendingSession(workspaceA);
        Session second = savePendingSession(workspaceA);
        Session other = savePendingSession(workspaceB);
        store.save(first.getId(), FileSlot.REPORT, serializer, new AnalysisReport(new ParserInfo()));
        store.save(second.getId(), FileSlot.REPORT, serializer, new AnalysisReport(new ParserInfo()));
        store.save(other.getId(), FileSlot.REPORT, serializer, new AnalysisReport(new ParserInfo()));

        assertThat(workspaceService.deleteById(workspaceA)).isTrue();

        assertThat(workspaces.findById(workspaceA)).isEmpty();
        assertThat(sessions.findByIdAndWorkspaceId(first.getId(), workspaceA)).isEmpty();
        assertThat(sessions.findByIdAndWorkspaceId(second.getId(), workspaceA)).isEmpty();
        assertThat(store.find(first.getId(), FileSlot.REPORT)).isEmpty();
        assertThat(store.find(second.getId(), FileSlot.REPORT)).isEmpty();
        assertThat(Files.exists(store.root().resolve(first.getId()))).isFalse();
        assertThat(Files.exists(store.root().resolve(second.getId()))).isFalse();

        assertThat(workspaces.findById(workspaceB)).isPresent();
        assertThat(sessions.findByIdAndWorkspaceId(other.getId(), workspaceB)).isPresent();
        assertThat(store.find(other.getId(), FileSlot.REPORT)).isPresent();
    }

    @Test
    @DisplayName("deleting a workspace without sessions succeeds")
    void test_workspace_delete_without_sessions_succeeds() {
        WorkspaceService workspaceService = new WorkspaceService(workspaces, store);

        assertThat(workspaceService.deleteById(workspaceA)).isTrue();

        assertThat(workspaces.findById(workspaceA)).isEmpty();
        assertThat(workspaces.findById(workspaceB)).isPresent();
    }

    @Test
    @DisplayName("deleting an unknown workspace returns false")
    void test_workspace_delete_unknown_returns_false() {
        WorkspaceService workspaceService = new WorkspaceService(workspaces, store);

        assertThat(workspaceService.deleteById(UUID.randomUUID().toString())).isFalse();
    }
}

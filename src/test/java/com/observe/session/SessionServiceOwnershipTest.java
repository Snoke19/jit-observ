package com.observe.session;

import com.observe.domain.analysis.SessionAnalysis;
import com.observe.domain.analysis.SessionAnalysisResult;
import com.observe.domain.analysis.model.AnalysisReport;
import com.observe.domain.analysis.model.ParserInfo;
import com.observe.domain.analysis.parser.LogFormat;
import com.observe.domain.analysis.parser.configuration.ParseConfiguration;
import com.observe.domain.compiled_methods.model.CompiledMethodInfo;
import com.observe.domain.compiled_methods.model.CompiledMethodsInfo;
import com.observe.domain.compiled_methods.repository.CompiledMethodRepository;
import com.observe.domain.session.SessionService;
import com.observe.domain.session.dto.SessionResponse;
import com.observe.domain.session.dto.SessionSummaryResponse;
import com.observe.domain.session.file_store.FileSlot;
import com.observe.domain.session.file_store.SessionFileStore;
import com.observe.domain.session.model.Session;
import com.observe.domain.session.report.SessionReportStore;
import com.observe.domain.session.repository.SessionRepository;
import com.observe.domain.session.serialization.ReportSerializer;
import com.observe.domain.workspace.WorkspaceService;
import com.observe.domain.workspace.model.Workspace;
import com.observe.domain.workspace.repository.WorkspaceRepository;
import com.observe.exception.*;
import com.observe.shared.persistence.PersistenceException;
import com.observe.shared.persistence.jdbc.JdbcTemplate;
import com.observe.shared.persistence.sqlite.LiquibaseMigrator;
import com.observe.shared.persistence.sqlite.SqliteDataSource;
import com.observe.shared.persistence.sqlite.SqliteTransactionManager;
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
import java.util.*;
import java.util.concurrent.*;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.*;
import static org.assertj.core.api.AssertionsForClassTypes.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

@DisplayName("SessionService workspace ownership")
class SessionServiceOwnershipTest {

    @TempDir
    private Path tempDir;

    private SessionRepository sessions;
    private WorkspaceRepository workspaces;
    private CompiledMethodRepository compiledMethods;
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
        AnalysisReport nextRead;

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
            if (nextRead != null) {
                return nextRead;
            }
            return AnalysisReport.builder()
                .parserInfo(new ParserInfo())
                .build();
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
        compiledMethods = new CompiledMethodRepository(jdbc, transactions);
        service = new SessionService(
            new SessionReportStore(store, serializer),
            sessions,
            workspaces,
            compiledMethods,
            transactions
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
    @DisplayName("create-and-upload creates the session and parses the log in one transactional call")
    void test_create_and_upload_for_existing_workspace() {
        SessionResponse created = service.createAndUpload(
            workspaceA, "test1", new ByteArrayInputStream(MINIMAL_LOG), "a.log", defaultParseConfiguration()
        );

        assertThat(created.workspaceId()).isEqualTo(workspaceA);
        assertThat(created.state()).isEqualTo("DONE");
        assertThat(created.done()).isTrue();
        assertThat(created.name()).isEqualTo("test1");
        assertThat(created.reportSize()).isEqualTo(1L);

        Session loaded = sessions.findByIdAndWorkspaceId(created.id(), workspaceA).orElseThrow();
        assertThat(loaded.getState()).isEqualTo(Session.State.DONE);
        assertThat(loaded.getName()).isEqualTo("test1");
    }

    @Test
    @DisplayName("create-and-upload prefers the requested name over the uploaded filename")
    void test_create_and_upload_uses_requested_name() {
        SessionResponse created = service.createAndUpload(
            workspaceA, "my-session", new ByteArrayInputStream(MINIMAL_LOG), "hotspot.log", defaultParseConfiguration()
        );

        assertThat(created.name()).isEqualTo("my-session");

        Session loaded = sessions.findByIdAndWorkspaceId(created.id(), workspaceA).orElseThrow();
        assertThat(loaded.getName()).isEqualTo("my-session");
    }

    @Test
    @DisplayName("session operations accept uppercase workspace and session UUIDs")
    void accepts_uppercase_uuids() {
        String upperWorkspaceId = workspaceA.toUpperCase(Locale.ROOT);
        SessionResponse created = service.createAndUpload(
            upperWorkspaceId, "test1", new ByteArrayInputStream(MINIMAL_LOG), "a.log", defaultParseConfiguration()
        );
        String sessionId = created.id();
        String upperSessionId = sessionId.toUpperCase(Locale.ROOT);

        assertThat(created.workspaceId()).isEqualTo(workspaceA);
        assertThat(service.findByIdAndWorkspaceId(upperSessionId, upperWorkspaceId)).isPresent();
        assertThat(service.findSummariesByWorkspaceId(upperWorkspaceId).sessions())
            .extracting(SessionSummaryResponse::id)
            .contains(sessionId);

        assertThatCode(() -> service.delete(upperSessionId, upperWorkspaceId)).doesNotThrowAnyException();
        assertThat(sessions.findByIdAndWorkspaceId(sessionId, workspaceA)).isEmpty();
    }

    @Test
    @DisplayName("create-and-upload for an unknown workspace is rejected")
    void test_create_and_upload_for_unknown_workspace_is_rejected() {
        assertThatThrownBy(() -> service.createAndUpload(
            UUID.randomUUID().toString(), "test", new ByteArrayInputStream(MINIMAL_LOG), "x.log", defaultParseConfiguration())
        ).isInstanceOf(WorkspaceMissingException.class);
    }

    @Test
    @DisplayName("create-and-upload rethrows database failures that are not foreign-key violations")
    void test_create_and_upload_rethrows_unexpected_database_failure() throws Exception {
        try (Connection connection = dataSource.openConnection(); Statement statement = connection.createStatement()) {
            statement.execute(
                "CREATE TRIGGER fail_session_insert BEFORE INSERT ON sessions "
                    + "BEGIN SELECT RAISE(ABORT, 'simulated database failure'); END");
        }

        assertThatThrownBy(() -> service.createAndUpload(
            workspaceA, "test1", new ByteArrayInputStream(MINIMAL_LOG), "x.log", defaultParseConfiguration())
        ).isInstanceOf(PersistenceException.class);
    }

    @Test
    @DisplayName("missing session at the DONE update fails with SESSION_NOT_FOUND and removes files")
    void test_session_vanishes_before_done_update() throws Exception {
        SessionRepository racingSessions = spy(sessions);
        doReturn(Optional.empty()).when(racingSessions).update(any(Session.class));

        SessionService racingService = new SessionService(
            new SessionReportStore(store, serializer),
            racingSessions,
            workspaces,
            compiledMethods,
            transactions
        );

        assertThatThrownBy(() -> racingService.createAndUpload(
            workspaceA, "test1", new ByteArrayInputStream(MINIMAL_LOG), "x.log", defaultParseConfiguration())
        ).isInstanceOf(SessionNotFoundException.class);

        try (var entries = Files.list(store.root())) {
            assertThat(entries.filter(Files::isDirectory).count()).isZero();
        }
        assertThat(sessions.findByWorkspaceId(workspaceA))
            .extracting(Session::getState)
            .containsOnly(Session.State.RUNNING);
    }

    @Test
    @DisplayName("failed upload keeps its original exception when the session vanished before markFailed")
    void test_failure_path_preserves_original_exception_when_session_vanished() throws Exception {
        try (Connection connection = dataSource.openConnection(); Statement statement = connection.createStatement()) {
            statement.execute(
                "CREATE TRIGGER vanish_session_update BEFORE UPDATE ON sessions "
                    + "BEGIN DELETE FROM sessions WHERE id = NEW.id; END");
        }

        try (MockedStatic<SessionAnalysis> analysis = mockStatic(SessionAnalysis.class)) {
            analysis.when(() -> SessionAnalysis.parse(anyString(), anyString(), any(Path.class), any(ParseConfiguration.class)))
                .thenThrow(new SessionParseException("invalid log"));

            assertThatThrownBy(() -> service.createAndUpload(
                workspaceA, "test1", new ByteArrayInputStream(MINIMAL_LOG), "x.log", defaultParseConfiguration())
            ).isInstanceOf(InvalidLogFileException.class)
                .isNotInstanceOf(SessionNotFoundException.class)
                .satisfies(e -> assertThat(e.getSuppressed()).isEmpty());
        }
    }

    @Test
    @DisplayName("parse failure remains INVALID_LOG when marking FAILED fails with a persistence exception")
    void test_parse_failure_survives_failing_mark_failed() throws Exception {
        try (Connection connection = dataSource.openConnection(); Statement statement = connection.createStatement()) {
            statement.execute(
                "CREATE TRIGGER fail_session_update BEFORE UPDATE ON sessions "
                    + "BEGIN SELECT RAISE(ABORT, 'simulated update failure'); END");
        }

        try (MockedStatic<SessionAnalysis> analysis = mockStatic(SessionAnalysis.class)) {
            analysis.when(() -> SessionAnalysis.parse(anyString(), anyString(), any(Path.class), any(ParseConfiguration.class)))
                .thenThrow(new SessionParseException("invalid log"));

            InvalidLogFileException failure = catchThrowableOfType(
                InvalidLogFileException.class,
                () -> service.createAndUpload(
                    workspaceA, "test1", new ByteArrayInputStream(MINIMAL_LOG), "x.log", defaultParseConfiguration()));

            assertThat(failure.getSuppressed()).singleElement().isInstanceOf(PersistenceException.class);
        }
    }

    @Test
    @DisplayName("storage failure remains STORAGE_FAILED when marking FAILED fails with a persistence exception")
    void test_storage_failure_survives_failing_mark_failed() throws Exception {
        try (Connection connection = dataSource.openConnection(); Statement statement = connection.createStatement()) {
            statement.execute(
                "CREATE TRIGGER fail_session_update BEFORE UPDATE ON sessions "
                    + "BEGIN SELECT RAISE(ABORT, 'simulated update failure'); END");
        }

        try (InputStream broken = new InputStream() {
            @Override
            public int read() throws IOException {
                throw new IOException("broken pipe");
            }
        }) {
            StorageFailedException failure = catchThrowableOfType(
                StorageFailedException.class,
                () -> service.createAndUpload(workspaceA, "test1", broken, "x.log", defaultParseConfiguration()));

            assertThat(failure.getSuppressed()).singleElement().isInstanceOf(PersistenceException.class);
        }
    }

    @Test
    @DisplayName("unexpected runtime failure survives a failing markFailed")
    void test_runtime_failure_survives_failing_mark_failed() throws Exception {
        try (Connection connection = dataSource.openConnection(); Statement statement = connection.createStatement()) {
            statement.execute(
                "CREATE TRIGGER fail_session_update BEFORE UPDATE ON sessions "
                    + "BEGIN SELECT RAISE(ABORT, 'simulated update failure'); END");
        }

        serializer.failWritesWithRuntimeException = true;
        try {
            assertThatThrownBy(() -> service.createAndUpload(
                workspaceA, "test1", new ByteArrayInputStream(MINIMAL_LOG), "x.log", defaultParseConfiguration())
            ).isInstanceOf(IllegalStateException.class)
                .satisfies(e -> assertThat(e.getSuppressed()).singleElement().isInstanceOf(PersistenceException.class));
        } finally {
            serializer.failWritesWithRuntimeException = false;
        }
    }

    @Test
    @DisplayName("failed DONE update rolls back compiled methods and removes the report file")
    void test_failed_done_update_rolls_back_compiled_methods() throws Exception {
        try (Connection connection = dataSource.openConnection(); Statement statement = connection.createStatement()) {
            statement.execute(
                "CREATE TRIGGER fail_done_update BEFORE UPDATE ON sessions "
                    + "WHEN NEW.state = 'DONE' "
                    + "BEGIN SELECT RAISE(ABORT, 'simulated update failure'); END");
        }

        CompiledMethodInfo method = CompiledMethodInfo.builder()
            .classSignature("com.demo.Alpha")
            .memberName("compute")
            .createdAt(Instant.now())
            .build();
        AnalysisReport report = AnalysisReport.builder()
            .parserInfo(new ParserInfo())
            .compiledMethodsInfo(CompiledMethodsInfo.of(List.of(method)))
            .build();

        try (MockedStatic<SessionAnalysis> analysis = mockStatic(SessionAnalysis.class)) {
            analysis.when(() -> SessionAnalysis.parse(anyString(), anyString(), any(Path.class), any(ParseConfiguration.class)))
                .thenReturn(new SessionAnalysisResult(Session.Status.OK, report));

            assertThatThrownBy(() -> service.createAndUpload(
                workspaceA, "test1", new ByteArrayInputStream(MINIMAL_LOG), "x.log", defaultParseConfiguration()))
                .isInstanceOf(PersistenceException.class);
        }

        List<Session> rows = sessions.findByWorkspaceId(workspaceA);
        assertThat(rows).hasSize(1);
        Session failed = rows.get(0);
        assertThat(failed.getState()).isEqualTo(Session.State.FAILED);
        assertThat(store.root().resolve(failed.getId().toString())).doesNotExist();
        assertThat(compiledMethods.countBySessionId(failed.getId())).isZero();
    }

    @Test
    @DisplayName("unreadable upload marks the session FAILED and a new upload succeeds")
    void test_failed_upload_can_be_retried() throws IOException {
        StorageFailedException failure;
        try (InputStream broken = new InputStream() {
            @Override
            public int read() throws IOException {
                throw new IOException("broken pipe");
            }
        }) {
            failure = catchThrowableOfType(
                StorageFailedException.class,
                () -> service.createAndUpload(workspaceA, "test1", broken, "x.log", defaultParseConfiguration()));
        }

        Session failedRow = sessions.findByIdAndWorkspaceId(failure.getSessionId(), workspaceA).orElseThrow();
        assertThat(failedRow.getState()).isEqualTo(Session.State.FAILED);
        assertThat(failedRow.getStatus()).isEqualTo(Session.Status.ERROR);

        SessionResponse retried = service.createAndUpload(workspaceA, "test1", new ByteArrayInputStream(MINIMAL_LOG), "y.log", defaultParseConfiguration());

        assertThat(retried.done()).isTrue();
        assertThat(retried.id()).isNotEqualTo(failure.getSessionId());
    }

    @Test
    void failedStagingRemovesTemporaryInput() throws IOException {
        Path uploads = SessionService.temporaryUploadDirectory();
        Files.createDirectories(uploads);
        Set<Path> before;
        try (var paths = Files.list(uploads)) {
            before = paths.collect(Collectors.toSet());
        }
        try (InputStream broken = new InputStream() {
            @Override
            public int read() throws IOException {
                throw new IOException("broken upload");
            }
        }) {
            assertThatThrownBy(() -> service.createAndUpload(workspaceA, "test1", broken, "broken.log", defaultParseConfiguration()))
                .isInstanceOf(StorageFailedException.class);
        }
        try (var paths = Files.list(uploads)) {
            assertThat(paths.collect(Collectors.toSet())).isEqualTo(before);
        }
    }

    @Test
    void reportWriteFailureIsStorageFailureAndNewUploadSucceeds() {
        serializer.failWritesWithIOException = true;

        StorageFailedException failure = catchThrowableOfType(
            StorageFailedException.class,
            () -> service.createAndUpload(
                workspaceA, "test1", new ByteArrayInputStream(MINIMAL_LOG), "test.log", defaultParseConfiguration())
        );

        String failedSessionId = failure.getSessionId();

        Session failedRow = sessions.findByIdAndWorkspaceId(failedSessionId, workspaceA).orElseThrow();
        assertThat(failedRow.getState()).isEqualTo(Session.State.FAILED);
        assertThat(failedRow.getStatus()).isEqualTo(Session.Status.ERROR);
        assertThat(store.root().resolve(failedSessionId)).doesNotExist();

        serializer.failWritesWithIOException = false;
        SessionResponse retried = service.createAndUpload(
            workspaceA, "test2", new ByteArrayInputStream(MINIMAL_LOG), "test.log", defaultParseConfiguration()
        );

        assertThat(retried.done()).isTrue();
        assertThat(retried.workspaceId()).isEqualTo(workspaceA);
        assertThat(retried.id()).isNotEqualTo(failedSessionId);
        assertThat(retried.reportSize()).isEqualTo(1L);

        Session completed = sessions.findByIdAndWorkspaceId(retried.id(), workspaceA).orElseThrow();
        assertThat(completed.getState()).isEqualTo(Session.State.DONE);
        assertThat(completed.getWorkspaceId()).isEqualTo(workspaceA);
        assertThat(completed.getReportFileSize()).isEqualTo(1L);
    }

    @Test
    void parseFailureRemainsInvalidLogAndNewUploadSucceeds() {
        String failedSessionId;
        try (MockedStatic<SessionAnalysis> analysis = mockStatic(SessionAnalysis.class)) {
            analysis.when(() -> SessionAnalysis.parse(anyString(), anyString(), any(Path.class), any(ParseConfiguration.class)))
                .thenThrow(new SessionParseException("invalid log"));

            InvalidLogFileException failure = catchThrowableOfType(
                InvalidLogFileException.class,
                () -> service.createAndUpload(
                    workspaceA, "test1", new ByteArrayInputStream(MINIMAL_LOG), "test.log", defaultParseConfiguration())
            );

            failedSessionId = failure.getSessionId();
            assertThat(failure.getReason()).isEqualTo("invalid log");
        }

        Session failedRow = sessions.findByIdAndWorkspaceId(failedSessionId, workspaceA).orElseThrow();
        assertThat(failedRow.getState()).isEqualTo(Session.State.FAILED);
        assertThat(failedRow.getStatus()).isEqualTo(Session.Status.ERROR);

        SessionResponse retried = service.createAndUpload(
            workspaceA, "test2", new ByteArrayInputStream(MINIMAL_LOG), "test.log", defaultParseConfiguration()
        );
        assertThat(retried.done()).isTrue();
        assertThat(retried.id()).isNotEqualTo(failedSessionId);
    }

    @Test
    void parserReadIOExceptionIsAStorageFailure() {
        try (MockedStatic<SessionAnalysis> analysis = mockStatic(SessionAnalysis.class)) {
            analysis.when(() -> SessionAnalysis.parse(anyString(), anyString(), any(Path.class), any(ParseConfiguration.class)))
                .thenThrow(new SessionParseException("parser failed", new IOException("disk error")));

            StorageFailedException failure = catchThrowableOfType(
                StorageFailedException.class,
                () -> service.createAndUpload(
                    workspaceA, "test1", new ByteArrayInputStream(MINIMAL_LOG), "test.log", defaultParseConfiguration()
                )
            );

            assertThat(sessions.findByIdAndWorkspaceId(failure.getSessionId(), workspaceA).orElseThrow().getState())
                .isEqualTo(Session.State.FAILED);
        }
    }

    @Test
    @DisplayName("unexpected failure marks the session FAILED instead of leaving it RUNNING")
    void test_unexpected_failure_marks_session_failed() {
        serializer.failWritesWithRuntimeException = true;

        assertThatThrownBy(() -> service.createAndUpload(workspaceA, "test1",
            new ByteArrayInputStream(new byte[0]), "x.log", defaultParseConfiguration()))
            .isInstanceOf(IllegalStateException.class);

        List<Session> rows = sessions.findByWorkspaceId(workspaceA);
        assertThat(rows).hasSize(1);
        assertThat(rows.get(0).getWorkspaceId()).isEqualTo(workspaceA);
        assertThat(rows.get(0).getState()).isEqualTo(Session.State.FAILED);
        assertThat(rows.get(0).getStatus()).isEqualTo(Session.Status.ERROR);
    }

    @Test
    @DisplayName("concurrent create-and-upload requests parse serially and both succeed")
    void test_concurrent_uploads_serialize_and_both_succeed() throws Exception {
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
                () -> service.createAndUpload(workspaceA, "test1", blocking, "first.log", defaultParseConfiguration())
            );

            assertThat(copyStarted.await(5, TimeUnit.SECONDS)).isTrue();

            Future<SessionResponse> second = executor.submit(
                () -> service.createAndUpload(
                    workspaceA, "second", new ByteArrayInputStream(MINIMAL_LOG), "second.log", defaultParseConfiguration()
                )
            );

            SessionResponse secondResult = second.get(10, TimeUnit.SECONDS);

            releaseCopy.countDown();

            SessionResponse firstResult = first.get(10, TimeUnit.SECONDS);
            assertThat(firstResult.id()).isNotEqualTo(secondResult.id());
            assertThat(firstResult.name()).isEqualTo("test1");
            assertThat(secondResult.name()).isEqualTo("second");
            assertThat(firstResult.done()).isTrue();
            assertThat(secondResult.done()).isTrue();

            assertThat(sessions.findByIdAndWorkspaceId(firstResult.id(), workspaceA).orElseThrow().getState())
                .isEqualTo(Session.State.DONE);
            assertThat(sessions.findByIdAndWorkspaceId(secondResult.id(), workspaceA).orElseThrow().getState())
                .isEqualTo(Session.State.DONE);
            assertThat(store.find(firstResult.id(), FileSlot.REPORT)).isPresent();
            assertThat(store.find(secondResult.id(), FileSlot.REPORT)).isPresent();
        } finally {
            releaseCopy.countDown();
            executor.shutdownNow();
            assertThat(executor.awaitTermination(10, TimeUnit.SECONDS)).isTrue();
        }
    }

    @Test
    @DisplayName("parser-info of another workspace is rejected without reading the report")
    void test_parser_info_of_foreign_session_is_rejected() throws IOException {
        Session session = savePendingSession(workspaceA);
        store.write(
            session.getId().toString(),
            FileSlot.REPORT,
            out -> serializer.write(AnalysisReport.builder().parserInfo(new ParserInfo()).build(), out)
        );

        Session done = sessions.update(Session.builder()
            .id(UUID.fromString(session.getId().toString()))
            .name(session.getName())
            .createdAt(session.getCreatedAt())
            .state(Session.State.DONE)
            .status(Session.Status.OK)
            .workspaceId(workspaceA)
            .build()).orElseThrow();

        assertThatThrownBy(() -> service.findReportParserInfo(workspaceB, done.getId().toString()))
            .isInstanceOf(SessionNotFoundException.class)
            .hasMessageContaining(done.getId().toString());

        assertThat(serializer.reads).isZero();
    }

    @Test
    void nonDoneSessionsNeverReadStaleReports() throws IOException {
        Session session = savePendingSession(workspaceA);
        store.write(
            session.getId().toString(),
            FileSlot.REPORT,
            out -> serializer.write(AnalysisReport.builder().parserInfo(new ParserInfo()).build(), out)
        );
        for (Session.State state : new Session.State[]{Session.State.PENDING, Session.State.RUNNING, Session.State.FAILED}) {
            Session current = sessions.update(Session.builder()
                .id(UUID.fromString(session.getId().toString()))
                .name(session.getName())
                .createdAt(session.getCreatedAt())
                .state(state)
                .build()).orElseThrow();

            assertThatThrownBy(() -> service.findReportParserInfo(workspaceA, current.getId().toString()))
                .isInstanceOf(ReportFileNotFoundException.class)
                .hasMessageContaining(current.getId().toString());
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
            out -> serializer.write(AnalysisReport.builder().parserInfo(new ParserInfo()).build(), out)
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
            out -> serializer.write(AnalysisReport.builder().parserInfo(new ParserInfo()).build(), out)
        );

        assertThatThrownBy(() -> service.delete(session.getId().toString(), workspaceB))
            .isInstanceOf(SessionNotFoundException.class);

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
        store.write(first.getId().toString(), FileSlot.REPORT, out ->
            serializer.write(AnalysisReport.builder().parserInfo(new ParserInfo()).build(), out));
        store.write(second.getId().toString(), FileSlot.REPORT, out ->
            serializer.write(AnalysisReport.builder().parserInfo(new ParserInfo()).build(), out));
        store.write(other.getId().toString(), FileSlot.REPORT, out ->
            serializer.write(AnalysisReport.builder().parserInfo(new ParserInfo()).build(), out));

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
        sessions.save(session, workspaceId);
        return session;
    }

    private ParseConfiguration defaultParseConfiguration() {
        return new ParseConfiguration(LogFormat.HOTSPOT, tempDir.toString(), tempDir.toString());
    }
}

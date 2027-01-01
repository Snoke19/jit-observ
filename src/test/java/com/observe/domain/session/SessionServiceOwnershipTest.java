package com.observe.domain.session;

import com.observe.domain.compiled_methods.repository.CompiledMethodRepository;
import com.observe.domain.jitlog.AnalysisReport;
import com.observe.domain.jitlog.JitLogFormat;
import com.observe.domain.jitlog.JitLogParser;
import com.observe.domain.jitlog.ParserInfo;
import com.observe.domain.session.dto.SessionResponse;
import com.observe.domain.session.file_store.FileSlot;
import com.observe.domain.session.file_store.SessionFileStore;
import com.observe.domain.session.model.Session;
import com.observe.domain.session.repository.SessionRepository;
import com.observe.domain.session.serialization.ReportSerializer;
import com.observe.domain.workspace.WorkspaceService;
import com.observe.domain.workspace.model.Workspace;
import com.observe.domain.workspace.repository.WorkspaceRepository;
import com.observe.exception.*;
import com.observe.infrastructure.jitlog.parser.JitLogAnalyzer;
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
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.*;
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

        CompiledMethodRepository compiledMethods = new CompiledMethodRepository(jdbc, transactions);
        SessionReportStore reportStore = new SessionReportStore(store, serializer);
        SessionUploadPipeline uploadProcessor = new SessionUploadPipeline(
            reportStore, sessions, compiledMethods, transactions, JitLogAnalyzer::analyze
        );

        service = new SessionService(reportStore, sessions, workspaces, uploadProcessor);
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
    @DisplayName("create-and-upload for an unknown workspace is rejected")
    void test_create_and_upload_for_unknown_workspace_is_rejected() {
        assertThatThrownBy(() -> service.createAndUpload(
            UUID.randomUUID().toString(), "test", new ByteArrayInputStream(MINIMAL_LOG), "x.log", JitLogFormat.HOTSPOT)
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
            workspaceA, "test1", new ByteArrayInputStream(MINIMAL_LOG), "x.log", JitLogFormat.HOTSPOT)
        ).isInstanceOf(PersistenceException.class);
    }

    @Test
    @DisplayName("session status is OK without parser warnings and WARN with warnings")
    void test_session_status_is_derived_from_parser_warnings() {
        AnalysisReport clean = AnalysisReport.builder()
            .parserInfo(ParserInfo.builder().warnings(List.of()).build())
            .build();
        AnalysisReport warned = AnalysisReport.builder()
            .parserInfo(ParserInfo.builder().warnings(List.of("warning")).build())
            .build();

        try (MockedStatic<JitLogAnalyzer> analysis = mockStatic(JitLogAnalyzer.class)) {
            analysis.when(() -> JitLogAnalyzer.analyze(anyString(), anyString(), any(Path.class), any(JitLogFormat.class)))
                .thenReturn(new JitLogParser.Result(clean, null, List.of()), new JitLogParser.Result(warned, null, List.of()));

            assertThat(service.createAndUpload(
                workspaceA, "clean", new ByteArrayInputStream(MINIMAL_LOG), "x.log", JitLogFormat.HOTSPOT).status())
                .isEqualTo("OK");
            assertThat(service.createAndUpload(
                workspaceA, "warned", new ByteArrayInputStream(MINIMAL_LOG), "x.log", JitLogFormat.HOTSPOT).status())
                .isEqualTo("WARN");
        }
    }

    @Test
    @DisplayName("successful upload persists class locations reported by the parser")
    void test_upload_persists_class_locations() {
        AnalysisReport report = AnalysisReport.builder()
            .parserInfo(ParserInfo.builder().warnings(List.of()).build())
            .build();

        try (MockedStatic<JitLogAnalyzer> analysis = mockStatic(JitLogAnalyzer.class)) {
            analysis.when(() -> JitLogAnalyzer.analyze(anyString(), anyString(), any(Path.class), any(JitLogFormat.class)))
                .thenReturn(new JitLogParser.Result(report, null, List.of("/classes", "/lib/deps.jar")));

            SessionResponse response = service.createAndUpload(
                workspaceA, "with-locations", new ByteArrayInputStream(MINIMAL_LOG), "x.log", JitLogFormat.HOTSPOT);

            Session stored = sessions.findByIdAndWorkspaceId(response.id(), workspaceA).orElseThrow();
            assertThat(stored.getClassLocations()).containsExactly("/classes", "/lib/deps.jar");
        }
    }

    @Test
    @DisplayName("failed upload keeps its original exception when the session vanished before markFailed")
    void test_failure_path_preserves_original_exception_when_session_vanished() throws Exception {
        try (Connection connection = dataSource.openConnection(); Statement statement = connection.createStatement()) {
            statement.execute(
                "CREATE TRIGGER vanish_session_update BEFORE UPDATE ON sessions "
                    + "BEGIN DELETE FROM sessions WHERE id = NEW.id; END");
        }

        try (MockedStatic<JitLogAnalyzer> analysis = mockStatic(JitLogAnalyzer.class)) {
            analysis.when(() -> JitLogAnalyzer.analyze(anyString(), anyString(), any(Path.class), any(JitLogFormat.class)))
                .thenThrow(new SessionParseException(SessionParseException.Kind.INVALID_INPUT, "invalid log"));

            assertThatThrownBy(() -> service.createAndUpload(
                workspaceA, "test1", new ByteArrayInputStream(MINIMAL_LOG), "x.log", JitLogFormat.HOTSPOT)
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

        try (MockedStatic<JitLogAnalyzer> analysis = mockStatic(JitLogAnalyzer.class)) {
            analysis.when(() -> JitLogAnalyzer.analyze(anyString(), anyString(), any(Path.class), any(JitLogFormat.class)))
                .thenThrow(new SessionParseException(SessionParseException.Kind.INVALID_INPUT, "invalid log"));

            InvalidLogFileException failure = catchThrowableOfType(
                InvalidLogFileException.class,
                () -> service.createAndUpload(
                    workspaceA, "test1", new ByteArrayInputStream(MINIMAL_LOG), "x.log", JitLogFormat.HOTSPOT));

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
                () -> service.createAndUpload(workspaceA, "test1", broken, "x.log", JitLogFormat.HOTSPOT));

            assertThat(failure.getSuppressed()).singleElement().isInstanceOf(PersistenceException.class);
        }
    }

    @Test
    void failedStagingRemovesTemporaryInput() throws IOException {
        Path uploads = SessionUploadPipeline.temporaryUploadDirectory();
        Files.createDirectories(uploads);
        Set<Path> before;

        try (Stream<Path> paths = Files.list(uploads)) {
            before = paths.collect(Collectors.toSet());
        }

        try (InputStream broken = new InputStream() {
            @Override
            public int read() throws IOException {
                throw new IOException("broken upload");
            }
        }) {
            assertThatThrownBy(() -> service.createAndUpload(workspaceA, "test1", broken, "broken.log", JitLogFormat.HOTSPOT))
                .isInstanceOf(StorageFailedException.class);
        }

        try (Stream<Path> paths = Files.list(uploads)) {
            assertThat(paths.collect(Collectors.toSet())).isEqualTo(before);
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

        assertThatThrownBy(() -> service.findSessionParseInfo(workspaceB, done.getId().toString()))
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

            assertThatThrownBy(() -> service.findSessionParseInfo(workspaceA, current.getId().toString()))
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

}

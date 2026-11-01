package com.observe.session;

import com.observe.analysis.model.AnalysisReport;
import com.observe.analysis.model.ParserInfo;
import com.observe.session.model.Session;
import com.observe.session.repository.SessionRepository;
import com.observe.session.serialization.ReportSerializer;
import com.observe.shared.persistence.sqlite.LiquibaseMigrator;
import com.observe.shared.persistence.sqlite.SqliteDataSource;
import com.observe.shared.persistence.sqlite.statement.JdbcTemplate;
import com.observe.workspace.FileSlot;
import com.observe.workspace.Workspace;
import com.observe.workspace.WorkspaceRepository;
import com.observe.workspace.WorkspaceStore;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("SessionService workspace ownership")
class SessionServiceOwnershipTest {

    @TempDir
    private Path tempDir;

    private SessionRepository sessions;
    private WorkspaceRepository workspaces;
    private WorkspaceStore store;
    private RecordingSerializer serializer;
    private SessionService service;

    private String workspaceA;
    private String workspaceB;

    private static final class RecordingSerializer implements ReportSerializer {
        int writes;
        int reads;

        @Override
        public void write(AnalysisReport report, OutputStream out) throws IOException {
            writes++;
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
        store = WorkspaceStore.atPath(tempDir.resolve("store"));
        serializer = new RecordingSerializer();
        service = new SessionService(store, serializer, sessions, workspaces);

        workspaceA = saveWorkspace("workspace-a");
        workspaceB = saveWorkspace("workspace-b");
    }

    private String saveWorkspace(String name) {
        Workspace workspace = workspaces.save(name, null).orElseThrow();
        return workspace.getId().toString();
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

        UploadResult result = service.upload(
            workspaceB, session.getId(), new ByteArrayInputStream(new byte[0]), "evil.log");

        assertThat(result).isInstanceOf(UploadResult.SessionMissing.class);
        assertThat(serializer.reads).isZero();
        assertThat(serializer.writes).isZero();
        assertThat(sessions.findByIdAndWorkspaceId(session.getId(), workspaceA).orElseThrow().getState())
            .isEqualTo(Session.State.PENDING);
    }

    @Test
    @DisplayName("upload to a session of the owning workspace passes the ownership check")
    void test_upload_to_own_session_passes_ownership() {
        Session session = savePendingSession(workspaceA);
        sessions.update(session.toBuilder().state(Session.State.DONE).status(Session.Status.OK).build())
            .orElseThrow();

        UploadResult result = service.upload(
            workspaceA, session.getId(), new ByteArrayInputStream(new byte[0]), "x.log");

        assertThat(result).isInstanceOf(UploadResult.NotPending.class);
    }

    @Test
    @DisplayName("upload to an unknown workspace returns workspace 404")
    void test_upload_to_unknown_workspace_is_rejected() {
        Session session = savePendingSession(workspaceA);

        UploadResult result = service.upload(
            UUID.randomUUID().toString(), session.getId(), new ByteArrayInputStream(new byte[0]), "x.log");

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

        assertThat(failed).isInstanceOf(UploadResult.Failed.class);
        Session failedRow = sessions.findByIdAndWorkspaceId(session.getId(), workspaceA).orElseThrow();
        assertThat(failedRow.getState()).isEqualTo(Session.State.FAILED);
        assertThat(failedRow.getStatus()).isEqualTo(Session.Status.ERROR);

        UploadResult retried = service.upload(
            workspaceA, session.getId(), new ByteArrayInputStream(new byte[0]), "y.log");

        assertThat(retried).isInstanceOf(UploadResult.Accepted.class);
        assertThat(sessions.findByIdAndWorkspaceId(session.getId(), workspaceA).orElseThrow().getState())
            .isEqualTo(Session.State.DONE);
    }

    @Test
    @DisplayName("parser-info of another workspace returns empty without reading the report")
    void test_parser_info_of_foreign_session_is_rejected() throws IOException {
        Session session = savePendingSession(workspaceA);
        store.save(session.getId(), FileSlot.REPORT, serializer, new AnalysisReport(new ParserInfo()));

        assertThat(service.findByIdAndWorkspaceId(session.getId(), workspaceA)).isPresent();
        assertThat(service.findReportParserInfo(session.getId())).isPresent();
        int readsAfterOwnedAccess = serializer.reads;

        assertThat(service.findByIdAndWorkspaceId(session.getId(), workspaceB)).isEmpty();
        assertThat(serializer.reads).isEqualTo(readsAfterOwnedAccess);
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
        com.observe.workspace.WorkspaceService workspaceService =
            new com.observe.workspace.WorkspaceService(workspaces, store);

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
        com.observe.workspace.WorkspaceService workspaceService =
            new com.observe.workspace.WorkspaceService(workspaces, store);

        assertThat(workspaceService.deleteById(workspaceA)).isTrue();

        assertThat(workspaces.findById(workspaceA)).isEmpty();
        assertThat(workspaces.findById(workspaceB)).isPresent();
    }

    @Test
    @DisplayName("deleting an unknown workspace returns false")
    void test_workspace_delete_unknown_returns_false() {
        com.observe.workspace.WorkspaceService workspaceService =
            new com.observe.workspace.WorkspaceService(workspaces, store);

        assertThat(workspaceService.deleteById(UUID.randomUUID().toString())).isFalse();
    }
}

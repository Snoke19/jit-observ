package com.observe.session;

import com.observe.domain.analysis.AnalysisReport;
import com.observe.domain.analysis.report.parserinfo.ParserInfo;
import com.observe.domain.session.file_store.FileSlot;
import com.observe.domain.session.file_store.SessionFileStore;
import com.observe.domain.session.model.Session;
import com.observe.domain.session.repository.SessionRepository;
import com.observe.domain.session.serialization.ReportSerializer;
import com.observe.domain.workspace.model.Workspace;
import com.observe.domain.workspace.repository.WorkspaceRepository;
import com.observe.shared.StartupReconciliation;
import com.observe.shared.persistence.jdbc.JdbcTemplate;
import com.observe.shared.persistence.sqlite.LiquibaseMigrator;
import com.observe.shared.persistence.sqlite.SqliteDataSource;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@DisplayName("StartupReconciliation recovery")
class StartupReconciliationTest {

    @TempDir
    private Path tempDir;

    private String workspaceId;

    private SessionFileStore store;
    private StubSerializer serializer;
    private SessionRepository sessions;

    private static final class StubSerializer implements ReportSerializer {
        boolean failReads;
        int reads;

        @Override
        public void write(AnalysisReport report, OutputStream out) throws IOException {
            out.write(7);
        }

        @Override
        public AnalysisReport read(InputStream in) throws IOException {
            reads++;
            if (failReads) {
                throw new IOException("corrupt report");
            }
            return AnalysisReport.builder().parserInfo(new ParserInfo()).build();
        }
    }

    private Session buildSession() {
        return Session.builder()
            .id(UUID.randomUUID())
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
        WorkspaceRepository workspaces = new WorkspaceRepository(jdbc);
        store = SessionFileStore.atPath(tempDir.resolve("store"));
        serializer = new StubSerializer();

        UUID id = UUID.randomUUID();
        Instant now = Instant.now();
        Workspace workspace = workspaces.save(Workspace.of(id, "test-workspace", null, now));
        workspaceId = workspace.id().toString();
    }

    @AfterEach
    void tearDown() {
        store.close();
    }

    private Session savePendingSession() {
        Session session = buildSession();
        sessions.save(session, workspaceId);
        return session;
    }

    private Session saveDoneSession() {
        Session pending = buildSession();
        sessions.save(pending, workspaceId);
        Session done = Session.builder()
            .id(UUID.fromString(pending.getId().toString()))
            .name(pending.getName())
            .createdAt(pending.getCreatedAt())
            .state(Session.State.DONE)
            .status(Session.Status.OK)
            .build();
        sessions.update(done);
        return done;
    }

    private StartupReconciliation reconciliation() {
        return new StartupReconciliation(sessions, store, serializer);
    }

    private void markDoneWithReportSize(Session session) {
        sessions.update(Session.builder()
            .id(session.getId())
            .name(session.getName())
            .createdAt(session.getCreatedAt())
            .state(Session.State.DONE)
            .status(Session.Status.OK)
            .reportFileSize((long) 3)
            .build());
    }

    @Test
    @DisplayName("orphaned session directory without a database row is removed")
    void test_orphan_dir_is_removed() throws IOException {
        String orphanId = UUID.randomUUID().toString();
        Path orphanDir = store.root().resolve(orphanId);
        Files.createDirectories(orphanDir);
        Files.write(orphanDir.resolve("report.json"), new byte[]{1, 2, 3});

        StartupReconciliation.Report report = reconciliation().run();

        assertThat(Files.exists(orphanDir)).isFalse();
        assertThat(report.orphanDirsRemoved()).isEqualTo(1);
    }

    @Test
    @DisplayName("leftover temporary files are removed but real reports are kept")
    void test_temp_files_are_removed() throws IOException {
        Session session = saveDoneSession();
        store.write(
            session.getId().toString(),
            FileSlot.REPORT,
            out -> serializer.write(AnalysisReport.builder().parserInfo(new ParserInfo()).build(), out)
        );
        Path tmp = store.root().resolve(session.getId().toString()).resolve("report-12345.tmp");
        Files.createFile(tmp);

        StartupReconciliation.Report report = reconciliation().run();

        assertThat(Files.exists(tmp)).isFalse();
        assertThat(store.find(session.getId().toString(), FileSlot.REPORT)).isPresent();
        assertThat(report.tempFilesRemoved()).isEqualTo(1);
        assertThat(sessions.findByIdAndWorkspaceId(session.getId().toString(), workspaceId).orElseThrow().getState())
            .isEqualTo(Session.State.DONE);
    }

    @Test
    @DisplayName("DONE session with a missing report file is marked FAILED")
    void test_done_without_file_is_marked_failed() {
        Session session = saveDoneSession();

        StartupReconciliation.Report report = reconciliation().run();

        Session repaired = sessions.findByIdAndWorkspaceId(session.getId().toString(), workspaceId).orElseThrow();
        assertThat(repaired.getState()).isEqualTo(Session.State.FAILED);
        assertThat(repaired.getStatus()).isEqualTo(Session.Status.ERROR);
        assertThat(report.sessionsMarkedFailed()).isEqualTo(1);
    }

    @Test
    @DisplayName("DONE session with a corrupt report file of matching stored size is marked FAILED")
    void test_done_with_corrupt_file_is_marked_failed() throws IOException {
        serializer.failReads = true;
        Session session = saveDoneSession();
        Path dir = store.root().resolve(session.getId().toString());
        Files.createDirectories(dir);
        Files.write(dir.resolve("report.json"), new byte[]{9, 9, 9});
        markDoneWithReportSize(session);

        StartupReconciliation.Report report = reconciliation().run();

        assertThat(serializer.reads).isEqualTo(1);
        Session repaired = sessions.findByIdAndWorkspaceId(session.getId().toString(), workspaceId).orElseThrow();
        assertThat(repaired.getState()).isEqualTo(Session.State.FAILED);
        assertThat(repaired.getStatus()).isEqualTo(Session.Status.ERROR);
        assertThat(report.sessionsMarkedFailed()).isEqualTo(1);
        assertThat(store.find(session.getId().toString(), FileSlot.REPORT)).isEmpty();
    }

    @Test
    @DisplayName("DONE session with a readable report is left alone")
    void test_done_with_valid_report_is_untouched() throws IOException {
        Session session = saveDoneSession();
        store.write(
            session.getId().toString(),
            FileSlot.REPORT,
            out -> serializer.write(AnalysisReport.builder().parserInfo(new ParserInfo()).build(), out)
        );

        StartupReconciliation.Report report = reconciliation().run();

        assertThat(sessions.findByIdAndWorkspaceId(session.getId().toString(), workspaceId).orElseThrow().getState())
            .isEqualTo(Session.State.DONE);
        assertThat(report).isEqualTo(new StartupReconciliation.Report(1, 0, 0, 0));
    }

    @Test
    @DisplayName("session left RUNNING by a crash is marked FAILED")
    void test_running_session_is_marked_failed() {
        Session session = savePendingSession();
        sessions.update(Session.builder()
            .id(UUID.fromString(session.getId().toString()))
            .name(session.getName())
            .createdAt(session.getCreatedAt())
            .state(Session.State.RUNNING)
            .build());

        StartupReconciliation.Report report = reconciliation().run();

        Session repaired = sessions.findByIdAndWorkspaceId(session.getId().toString(), workspaceId).orElseThrow();
        assertThat(repaired.getState()).isEqualTo(Session.State.FAILED);
        assertThat(repaired.getStatus()).isEqualTo(Session.Status.ERROR);
        assertThat(report.sessionsMarkedFailed()).isEqualTo(1);
    }

    @Test
    @DisplayName("stray report file of a PENDING session is removed, row is unchanged")
    void test_stray_file_of_pending_session_is_removed() throws IOException {
        Session session = savePendingSession();
        store.write(
            session.getId().toString(),
            FileSlot.REPORT,
            out -> serializer.write(AnalysisReport.builder().parserInfo(new ParserInfo()).build(), out)
        );

        StartupReconciliation.Report report = reconciliation().run();

        assertThat(store.find(session.getId().toString(), FileSlot.REPORT)).isEmpty();
        assertThat(sessions.findByIdAndWorkspaceId(session.getId().toString(), workspaceId).orElseThrow().getState())
            .isEqualTo(Session.State.PENDING);
        assertThat(report.sessionsMarkedFailed()).isZero();
    }

    @Test
    @DisplayName("markFailed counts a session only when its update succeeds")
    void test_mark_failed_counts_only_successful_updates() {
        SessionRepository repo = mock(SessionRepository.class);
        SessionFileStore mockedStore = mock(SessionFileStore.class);
        ReportSerializer mockedSerializer = mock(ReportSerializer.class);
        when(mockedStore.root()).thenReturn(tempDir);
        Session running = Session.builder()
            .id(UUID.randomUUID())
            .name("session")
            .createdAt(Instant.now())
            .state(Session.State.RUNNING)
            .build();
        when(repo.findAll()).thenReturn(List.of(running));
        when(repo.update(any(Session.class))).thenAnswer(invocation -> Optional.of(invocation.getArgument(0)));

        StartupReconciliation.Report report = new StartupReconciliation(repo, mockedStore, mockedSerializer).run();

        assertThat(report.sessionsMarkedFailed()).isEqualTo(1);
        verify(repo).findAll();
        verify(repo).update(any(Session.class));
        verifyNoMoreInteractions(repo);
    }

    @Test
    @DisplayName("markFailed does not count a session that no longer exists, without an extra lookup")
    void test_mark_failed_skipped_when_session_vanished() {
        SessionRepository repo = mock(SessionRepository.class);
        SessionFileStore mockedStore = mock(SessionFileStore.class);
        ReportSerializer mockedSerializer = mock(ReportSerializer.class);
        when(mockedStore.root()).thenReturn(tempDir);
        Session running = Session.builder()
            .id(UUID.randomUUID())
            .name("session")
            .createdAt(Instant.now())
            .state(Session.State.RUNNING)
            .build();
        when(repo.findAll()).thenReturn(List.of(running));
        when(repo.update(any(Session.class))).thenReturn(Optional.empty());

        StartupReconciliation.Report report = new StartupReconciliation(repo, mockedStore, mockedSerializer).run();

        assertThat(report.sessionsMarkedFailed()).isZero();
        verify(repo).findAll();
        verify(repo).update(any(Session.class));
        verifyNoMoreInteractions(repo);
    }
}



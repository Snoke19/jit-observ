package com.observe.workspace;

import com.observe.analysis.model.AnalysisReport;
import com.observe.analysis.model.HeaderLine;
import com.observe.analysis.model.ParserInfo;
import com.observe.workspace.file_store.FileSlot;
import com.observe.workspace.file_store.WorkspaceFileStore;
import com.observe.workspace.file_store.serialization.JavaReportSerializer;
import com.observe.workspace.file_store.serialization.ReportSerializer;
import lombok.extern.slf4j.Slf4j;
import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

@Slf4j
class WorkspaceFileStoreTest {

    private WorkspaceFileStore workspaceFileStore;
    private final List<Path> extraCleanup = new ArrayList<>();

    @BeforeEach
    void setUp() throws IOException {
        workspaceFileStore = WorkspaceFileStore.initTempFolder();
    }

    @AfterEach
    void tearDown() {
        try {
            workspaceFileStore.close();
        } catch (Exception exp) {
            log.error(exp.getMessage(), exp);
        }

        extraCleanup.forEach(WorkspaceFileStoreTest::deleteRecursively);
    }

    @Test
    void test_saves_primary_log_inside_session_directory() throws IOException {
        Path result = saveReport("session-1", FileSlot.REPORT, "hello hotspot");

        assertEquals(workspaceFileStore.root().resolve("session-1").resolve(FileSlot.REPORT.filename()), result);
        assertEquals("hello hotspot", Files.readString(result));
    }

    @Test
    void test_sessions_are_physically_isolated() throws IOException {
        Path a = saveReport("session-a", FileSlot.REPORT, "AAA");
        Path b = saveReport("session-b", FileSlot.REPORT, "BBB");

        assertNotEquals(a, b);
        assertEquals("AAA", Files.readString(a));
        assertEquals("BBB", Files.readString(b));
    }

    @Test
    void test_saving_same_session_replaces_previous_primary_log() throws IOException {
        Path first = saveReport("same-session", FileSlot.REPORT, "old");
        Path second = saveReport("same-session", FileSlot.REPORT, "new");

        assertEquals(first, second);
        assertEquals("new", Files.readString(second));
    }

    @Test
    void test_java_serialized_report_round_trips_through_store() throws IOException {
        ParserInfo info = new ParserInfo();
        info.setLogFile("hotspot.log");
        info.getHeader().add(new HeaderLine(0L, "Java HotSpot(TM) 64-Bit Server VM"));
        AnalysisReport report = new AnalysisReport(info);

        JavaReportSerializer serializer = new JavaReportSerializer();
        Path file = workspaceFileStore.save("session-ser", FileSlot.REPORT, serializer, report);

        assertEquals(workspaceFileStore.root().resolve("session-ser").resolve("report.ser"), file);
        try (InputStream in = Files.newInputStream(file)) {
            assertEquals(report, serializer.read(in));
        }
    }

    @Test
    void test_failed_single_upload_does_not_corrupt_previously_valid_log() throws IOException {
        Path log = saveReport("session-1", FileSlot.REPORT, "old content");

        assertThrows(IOException.class, this::failingSingleSave);
        assertEquals("old content", Files.readString(log));
    }

    @Test
    void test_failed_single_upload_does_not_leave_temp_file_behind() throws IOException {
        Path sessionDir = workspaceFileStore.root().resolve("session-1");

        assertThrows(IOException.class, this::failingSingleSave);

        if (Files.exists(sessionDir)) {
            try (var files = Files.list(sessionDir)) {
                assertTrue(files.noneMatch(p -> p.toString().endsWith(".tmp")), "failed upload must clean up its temp file");
            }
        }
    }

    @Test
    void test_saves_attachment_in_correct_subdirectory() throws IOException {
        Path result = workspaceFileStore.save("session-1", FileSlot.ATTACHMENTS, "gc.log", content("gc data"));

        Path expected = workspaceFileStore.root()
            .resolve("session-1")
            .resolve(FileSlot.ATTACHMENTS.subdirectory())
            .resolve("gc.log");

        assertEquals(expected, result);
        assertEquals("gc data", Files.readString(result));
    }

    @ParameterizedTest
    @ValueSource(strings = {"hotspot.log", "gc.log", "recording.jfr", "output.txt", "logs.gz", "archive.zip"})
    void test_attachment_accepts_recognised_extensions(String filename) {

        assertDoesNotThrow(
            () -> workspaceFileStore.save("session-1", FileSlot.ATTACHMENTS, filename, content("data")),
            "extension should be accepted: " + filename);
    }

    @ParameterizedTest
    @ValueSource(strings = {"exploit.exe", "script.sh", "lib.jar", "App.class", "doc.pdf", "image.png", "data.bin"})
    void test_attachment_rejects_non_log_extensions(String filename) {

        assertThrows(IllegalArgumentException.class,
            () -> workspaceFileStore.save("session-1", FileSlot.ATTACHMENTS, filename, content("data")),
            "extension should be rejected: " + filename);
    }

    @ParameterizedTest
    @ValueSource(strings = {"GC.LOG", "RECORDING.JFR", "OUTPUT.TXT", "LOGS.GZ", "ARCHIVE.ZIP"})
    void test_attachment_extension_check_is_case_insensitive(String filename) {

        assertDoesNotThrow(
            () -> workspaceFileStore.save("session-1", FileSlot.ATTACHMENTS, filename, content("data")),
            "uppercase extension should be accepted: " + filename);
    }

    @Test
    void test_attachment_strips_path_traversal_from_filename() throws IOException {
        Path result = workspaceFileStore.save("session-1", FileSlot.ATTACHMENTS, "../../escape.log", content("data"));

        assertTrue(result.startsWith(workspaceFileStore.root()), "attachment must never land outside the workspace");
        assertEquals("escape.log", result.getFileName().toString(), "only the final filename component should be kept");
    }

    @Test
    void test_attachment_with_null_filename_throws() {

        assertThrows(NullPointerException.class,
            () -> workspaceFileStore.save("session-1", FileSlot.ATTACHMENTS, null, content("data")));
    }

    @Test
    void test_attachment_with_no_extension_is_rejected() {

        assertThrows(IllegalArgumentException.class,
            () -> workspaceFileStore.save("session-1", FileSlot.ATTACHMENTS, "recording", content("data")));
    }

    @Test
    void test_failed_attachment_upload_does_not_leave_temp_file_behind() throws IOException {
        Path attachmentsDir = workspaceFileStore.root()
            .resolve("session-1")
            .resolve(FileSlot.ATTACHMENTS.subdirectory());

        assertThrows(IOException.class,
            () -> workspaceFileStore.save("session-1", FileSlot.ATTACHMENTS, "gc.log", streamThatFailsMidWay()));

        if (Files.exists(attachmentsDir)) {
            try (var files = Files.list(attachmentsDir)) {
                assertTrue(files.noneMatch(p -> p.toString().endsWith(".tmp")), "failed upload must clean up its temp file");
            }
        }
    }

    @Test
    void test_custom_single_slot_writes_to_configured_filename() throws IOException {
        FileSlot.Single profileLog = new FileSlot.Single("profile-log", "profile.log");

        Path result = saveReport("session-1", profileLog, "profile data");

        assertEquals(workspaceFileStore.root().resolve("session-1").resolve("profile.log"), result);
        assertEquals("profile data", Files.readString(result));
    }

    @Test
    void test_custom_multi_slot_enforces_its_own_extension_policy() throws IOException {
        FileSlot.Multi jfrEvents = new FileSlot.Multi("jfr-events", "events", Set.of(".jfr"));

        Path result = workspaceFileStore.save("session-1", jfrEvents, "recording.jfr", content("jfr data"));

        assertTrue(result.toString().contains("events"));
        assertEquals("recording.jfr", result.getFileName().toString());

        assertThrows(IllegalArgumentException.class,
            () -> workspaceFileStore.save("session-1", jfrEvents, "gc.log", content("log")));
    }

    @Test
    void test_multiple_slots_in_same_session_do_not_interfere() throws IOException {
        FileSlot.Single profileLog = new FileSlot.Single("profile-log", "profile.log");
        FileSlot.Multi jfrEvents = new FileSlot.Multi("jfr-events", "events", Set.of(".jfr"));

        saveReport("session-1", FileSlot.REPORT, "hotspot");
        workspaceFileStore.save("session-1", FileSlot.ATTACHMENTS, "gc.log", content("gc"));
        saveReport("session-1", profileLog, "profile");
        workspaceFileStore.save("session-1", jfrEvents, "cpu.jfr", content("jfr"));

        assertEquals("hotspot", Files.readString(workspaceFileStore.root().resolve("session-1/" + FileSlot.REPORT.filename())));
        assertEquals("gc", Files.readString(workspaceFileStore.root().resolve("session-1/attachments/gc.log")));
        assertEquals("profile", Files.readString(workspaceFileStore.root().resolve("session-1/profile.log")));
        assertEquals("jfr", Files.readString(workspaceFileStore.root().resolve("session-1/events/cpu.jfr")));
    }

    @Test
    void test_find_returns_path_when_file_exists() throws IOException {
        saveReport("session-1", FileSlot.REPORT, "data");

        assertTrue(workspaceFileStore.find("session-1", FileSlot.REPORT).isPresent());
    }

    @Test
    void test_find_returns_empty_when_file_does_not_exist() {
        assertTrue(workspaceFileStore.find("session-1", FileSlot.REPORT).isEmpty());
    }

    @Test
    void test_find_returns_empty_after_session_deleted() throws IOException {
        saveReport("session-1", FileSlot.REPORT, "data");
        workspaceFileStore.deleteSession("session-1");

        assertTrue(workspaceFileStore.find("session-1", FileSlot.REPORT).isEmpty());
    }

    @Test
    void test_list_returns_all_saved_attachments() throws IOException {
        workspaceFileStore.save("session-1", FileSlot.ATTACHMENTS, "a.log", content("a"));
        workspaceFileStore.save("session-1", FileSlot.ATTACHMENTS, "b.jfr", content("b"));
        workspaceFileStore.save("session-1", FileSlot.ATTACHMENTS, "c.txt", content("c"));

        List<Path> found = workspaceFileStore.list("session-1", FileSlot.ATTACHMENTS);

        assertEquals(3, found.size());
        assertTrue(found.stream().allMatch(p -> p.startsWith(workspaceFileStore.root())));
    }

    @Test
    void test_list_returns_empty_when_no_attachments_saved() throws IOException {
        saveReport("session-1", FileSlot.REPORT, "log only");

        assertTrue(workspaceFileStore.list("session-1", FileSlot.ATTACHMENTS).isEmpty());
    }

    @Test
    void test_list_returns_empty_for_unknown_session() throws IOException {
        assertTrue(workspaceFileStore.list("no-such-session", FileSlot.ATTACHMENTS).isEmpty());
    }

    @Test
    void test_deleting_session_removes_everything_under_it() throws IOException {
        Path log = saveReport("session-to-delete", FileSlot.REPORT, "log");
        workspaceFileStore.save("session-to-delete", FileSlot.ATTACHMENTS, "recording.jfr", content("jfr"));

        workspaceFileStore.deleteSession("session-to-delete");

        assertFalse(Files.exists(log.getParent()));
    }

    @Test
    void test_delete_nonexistent_session_is_a_safe_no_op() {
        assertDoesNotThrow(() -> workspaceFileStore.deleteSession("does-not-exist"));
    }

    @Test
    void test_delete_session_cannot_escape_workspace_via_absolute_path() throws IOException {
        Path outside = externalPath("delete-outside");
        Files.createDirectories(outside);
        Files.writeString(outside.resolve("sentinel.txt"), "do not delete");

        assertThrows(IllegalArgumentException.class, () -> workspaceFileStore.deleteSession(outside.toString()));
        assertTrue(Files.exists(outside.resolve("sentinel.txt")));
    }

    @Test
    void test_delete_session_cannot_escape_workspace_via_traversal() throws IOException {
        Path outside = externalPath("delete-traversal");
        Files.createDirectories(outside);
        Files.writeString(outside.resolve("sentinel.txt"), "do not delete");

        assertThrows(IllegalArgumentException.class, () -> workspaceFileStore.deleteSession("../" + outside.getFileName()));
        assertTrue(Files.exists(outside.resolve("sentinel.txt")));
    }

    @Test
    void test_promotes_entire_staged_directory_and_removes_old_target() throws IOException {
        saveReport("staging-id", FileSlot.REPORT, "staged log");
        workspaceFileStore.save("staging-id", FileSlot.ATTACHMENTS, "recording.jfr", content("staged attachment"));
        saveReport("final-id", FileSlot.REPORT, "old target");
        workspaceFileStore.save("final-id", FileSlot.ATTACHMENTS, "old.jfr", content("must disappear"));

        Path promoted = workspaceFileStore.promoteStagedDir("staging-id", "final-id");

        assertEquals(workspaceFileStore.root().resolve("final-id"), promoted);
        assertEquals("staged log", Files.readString(promoted.resolve(FileSlot.REPORT.filename())));
        assertEquals("staged attachment", Files.readString(promoted.resolve(FileSlot.ATTACHMENTS.subdirectory()).resolve("recording.jfr")));
        assertFalse(Files.exists(promoted.resolve(FileSlot.ATTACHMENTS.subdirectory()).resolve("old.jfr")));
        assertFalse(Files.exists(workspaceFileStore.root().resolve("staging-id")));
    }

    @Test
    void test_promote_when_final_id_never_existed() throws IOException {
        saveReport("staging-id", FileSlot.REPORT, "staged");

        Path promoted = workspaceFileStore.promoteStagedDir("staging-id", "final-id");

        assertTrue(Files.isDirectory(promoted));
        assertEquals("staged", Files.readString(promoted.resolve(FileSlot.REPORT.filename())));
        assertFalse(Files.exists(workspaceFileStore.root().resolve("staging-id")));
    }

    @Test
    void test_failed_promotion_of_missing_staging_dir_does_not_create_final_directory() {
        assertThrows(IOException.class, () -> workspaceFileStore.promoteStagedDir("missing-staging", "final-id"));
        assertFalse(Files.exists(workspaceFileStore.root().resolve("final-id")));
    }

    @Test
    void test_self_promotion_does_not_destroy_staged_data() throws IOException {
        saveReport("same-id", FileSlot.REPORT, "important data");

        assertThrows(IOException.class, () -> workspaceFileStore.promoteStagedDir("same-id", "same-id"));

        Path dir = workspaceFileStore.root().resolve("same-id");
        assertTrue(Files.isDirectory(dir));
        assertEquals("important data", Files.readString(dir.resolve(FileSlot.REPORT.filename())));
    }

    @Test
    void test_null_session_id_is_rejected() {
        assertThrows(IllegalArgumentException.class, () -> saveReportUnchecked(null));
    }

    @Test
    void test_blank_session_id_is_rejected() {
        assertThrows(IllegalArgumentException.class, () -> saveReportUnchecked("   "));
    }

    @Test
    void test_session_id_with_embedded_slash_is_rejected() {
        assertThrows(IllegalArgumentException.class, () -> saveReportUnchecked("session/subdir"));
    }

    @Test
    void test_absolute_session_id_is_rejected() {
        Path outside = externalPath("absolute-escape");

        assertThrows(IllegalArgumentException.class, () -> saveReportUnchecked(outside.toString()));
        assertFalse(Files.exists(outside.resolve(FileSlot.REPORT.filename())));
    }

    @Test
    void test_parent_traversal_session_id_is_rejected() {
        String escapedId = "../workspace-escape-" + UUID.randomUUID();
        Path outside = workspaceFileStore.root().getParent().resolve(escapedId.substring("../".length()));
        extraCleanup.add(outside);

        assertThrows(IllegalArgumentException.class, () -> saveReportUnchecked(escapedId));
        assertFalse(Files.exists(outside.resolve(FileSlot.REPORT.filename())));
    }

    @Test
    void test_close_deletes_temp_folder_and_all_contents() throws IOException {
        Path root = workspaceFileStore.root();
        saveReport("s", FileSlot.REPORT, "data");

        workspaceFileStore.close();

        assertFalse(Files.exists(root));
    }

    @Test
    void test_close_is_idempotent() {
        assertDoesNotThrow(() -> {
            workspaceFileStore.close();
            workspaceFileStore.close();
            workspaceFileStore.close();
        });
    }

    @Test
    void test_save_single_after_close_throws() {
        workspaceFileStore.close();

        assertThrows(IllegalStateException.class, () -> saveReportUnchecked("s"));
    }

    @Test
    void test_save_multi_after_close_throws() {
        workspaceFileStore.close();

        assertThrows(IllegalStateException.class, () -> workspaceFileStore.save("s", FileSlot.ATTACHMENTS, "gc.log", content("x")));
    }

    @Test
    void test_promote_after_close_throws() throws IOException {
        saveReport("staging", FileSlot.REPORT, "data");
        workspaceFileStore.close();

        assertThrows(IllegalStateException.class, () -> workspaceFileStore.promoteStagedDir("staging", "final"));
    }

    @Test
    void test_at_path_workspace_does_not_delete_root_on_close() throws IOException {
        Path dir = Files.createTempDirectory("at-path-test-");
        extraCleanup.add(dir);

        try (WorkspaceFileStore atPath = WorkspaceFileStore.atPath(dir)) {
            ReportSerializer serializer = stubSerializer("data");
            atPath.save("session-1", FileSlot.REPORT, serializer, dummyReport());
        }

        assertTrue(Files.exists(dir));
    }

    @Test
    void test_concurrent_uploads_to_different_sessions_do_not_interfere() throws Exception {
        int count = 20;
        CountDownLatch ready = new CountDownLatch(count);
        CountDownLatch start = new CountDownLatch(1);
        CountDownLatch done = new CountDownLatch(count);
        List<Exception> errors = Collections.synchronizedList(new ArrayList<>());

        for (int i = 0; i < count; i++) {
            final String id = "session-" + i;
            final String payload = "content-" + i;
            new Thread(() -> {
                try {
                    ready.countDown();
                    start.await();
                    saveReport(id, FileSlot.REPORT, payload);
                } catch (Exception e) {
                    errors.add(e);
                } finally {
                    done.countDown();
                }
            }, "upload-" + i).start();
        }

        ready.await();
        start.countDown();
        assertTrue(done.await(15, TimeUnit.SECONDS), "uploads timed out");
        assertTrue(errors.isEmpty(), "concurrent uploads produced errors: " + errors);

        for (int i = 0; i < count; i++) {
            Path log = workspaceFileStore.root().resolve("session-" + i).resolve(FileSlot.REPORT.filename());
            assertEquals("content-" + i, Files.readString(log), "session-" + i + " content was corrupted");
        }
    }

    @Test
    void test_concurrent_overwrites_to_same_session_leave_file_in_consistent_state() throws Exception {
        int rounds = 50;

        for (int r = 0; r < rounds; r++) {
            CountDownLatch start = new CountDownLatch(1);
            CountDownLatch done = new CountDownLatch(2);
            List<Exception> errors = Collections.synchronizedList(new ArrayList<>());

            for (String payload : List.of("AAAAA", "BBBBB")) {
                new Thread(() -> {
                    try {
                        start.await();
                        saveReport("race-session", FileSlot.REPORT, payload);
                    } catch (Exception e) {
                        errors.add(e);
                    } finally {
                        done.countDown();
                    }
                }, "race-" + payload).start();
            }

            start.countDown();
            assertTrue(done.await(10, TimeUnit.SECONDS));
            assertTrue(errors.isEmpty(), "round " + r + " errors: " + errors);

            String result = Files.readString(workspaceFileStore.root().resolve("race-session").resolve(FileSlot.REPORT.filename()));
            assertTrue(result.equals("AAAAA") || result.equals("BBBBB"), "round " + r + ": torn write: [" + result + "]");
        }
    }

    private Path saveReport(String sessionId, FileSlot.Single slot, String payload) throws IOException {
        return workspaceFileStore.save(sessionId, slot, stubSerializer(payload), dummyReport());
    }

    private void saveReportUnchecked(String sessionId) {
        try {
            saveReport(sessionId, FileSlot.REPORT, "x");
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }

    private void failingSingleSave() throws IOException {
        ReportSerializer failing = new ReportSerializer() {
            @Override
            public void write(AnalysisReport report, OutputStream out) throws IOException {
                out.write("part".getBytes(StandardCharsets.UTF_8));
                out.flush();
                throw new IOException("simulated mid-stream failure");
            }

            @Override
            public AnalysisReport read(InputStream in) throws IOException {
                throw new IOException("not supported in test");
            }
        };
        workspaceFileStore.save("session-1", FileSlot.REPORT, failing, dummyReport());
    }

    private static ReportSerializer stubSerializer(String payload) {
        byte[] bytes = payload.getBytes(StandardCharsets.UTF_8);
        return new ReportSerializer() {
            @Override
            public void write(AnalysisReport report, OutputStream out) throws IOException {
                out.write(bytes);
            }

            @Override
            public AnalysisReport read(InputStream in) throws IOException {
                throw new IOException("not supported in test");
            }
        };
    }

    private static AnalysisReport dummyReport() {
        try {
            var field = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
            field.setAccessible(true);
            sun.misc.Unsafe unsafe = (sun.misc.Unsafe) field.get(null);
            return (AnalysisReport) unsafe.allocateInstance(AnalysisReport.class);
        } catch (Exception e) {
            throw new IllegalStateException("cannot allocate dummy ReportRunner", e);
        }
    }

    private Path externalPath(String label) {
        Path path = workspaceFileStore.root().getParent().resolve("workspace-test-" + label + "-" + UUID.randomUUID());
        extraCleanup.add(path);
        return path;
    }

    private static InputStream content(String value) {
        return new ByteArrayInputStream(value.getBytes(StandardCharsets.UTF_8));
    }

    private static InputStream streamThatFailsMidWay() {
        byte[] bytes = "partial content that never finishes".getBytes(StandardCharsets.UTF_8);
        return new InputStream() {
            private int position;

            @Override
            public int read() throws IOException {
                throw new IOException("simulated failure");
            }

            @Override
            public int read(@NotNull byte[] buf, int off, int len) throws IOException {
                if (position >= 4) throw new IOException("simulated mid-stream failure");
                int count = Math.min(len, 4 - position);
                System.arraycopy(bytes, position, buf, off, count);
                position += count;
                return count;
            }
        };
    }

    private static void deleteRecursively(Path dir) {
        if (dir == null || !Files.exists(dir)) return;
        try (var walk = Files.walk(dir)) {
            walk.sorted((a, b) -> Integer.compare(b.getNameCount(), a.getNameCount()))
                .forEach(path -> {
                    try {
                        Files.deleteIfExists(path);
                    } catch (IOException exp) {
                        log.error("Failed to delete workspace path: {}", path, exp);
                    }
                });
        } catch (IOException exp) {
            log.error("Failed to traverse workspace path for deletion: {}", dir, exp);
        }
    }
}

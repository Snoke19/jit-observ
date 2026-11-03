package com.observe.workspace;

import com.observe.analysis.model.AnalysisReport;
import com.observe.analysis.model.HeaderLine;
import com.observe.analysis.model.ParserInfo;
import com.observe.workspace.file_store.FileSlot;
import com.observe.workspace.file_store.WorkspaceFileStore;
import com.observe.workspace.file_store.serialization.JavaReportSerializer;
import com.observe.workspace.file_store.serialization.ReportSerializer;
import lombok.extern.slf4j.Slf4j;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.*;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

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
    void test_saves_report_inside_session_directory() throws IOException {
        Path result = saveReport("session-1", "hello hotspot");

        assertEquals(workspaceFileStore.root().resolve("session-1").resolve(FileSlot.REPORT.filename()), result);
        assertEquals("hello hotspot", Files.readString(result));
    }

    @Test
    void test_sessions_are_physically_isolated() throws IOException {
        Path a = saveReport("session-a", "AAA");
        Path b = saveReport("session-b", "BBB");

        assertNotEquals(a, b);
        assertEquals("AAA", Files.readString(a));
        assertEquals("BBB", Files.readString(b));
    }

    @Test
    void test_report_save_replaces_previous_file() throws IOException {
        Path first = saveReport("same-session", "old");
        Path second = saveReport("same-session", "new");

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
    void test_failed_report_save_does_not_corrupt_previous_file() throws IOException {
        Path reportFile = saveReport("session-1", "old content");

        assertThrows(IOException.class, this::failingReportSave);
        assertEquals("old content", Files.readString(reportFile));
    }

    @Test
    void test_failed_report_save_does_not_leave_temp_file() throws IOException {
        Path sessionDir = workspaceFileStore.root().resolve("session-1");

        assertThrows(IOException.class, this::failingReportSave);

        assertTrue(Files.isDirectory(sessionDir), "session directory must exist after the failed save");
        try (var files = Files.list(sessionDir)) {
            assertTrue(files.noneMatch(p -> p.toString().endsWith(".tmp")),
                "failed report save must clean up its temporary file");
        }
    }

    @Test
    void test_runtime_failure_during_report_save_preserves_previous_report_and_cleans_temp() throws IOException {
        Path reportFile = saveReport("session-1", "old content");

        assertThrows(IllegalStateException.class, this::runtimeFailingReportSave);

        assertEquals("old content", Files.readString(reportFile));
        Path sessionDir = reportFile.getParent();
        assertTrue(Files.isDirectory(sessionDir), "session directory must exist after the failed save");
        try (var files = Files.list(sessionDir)) {
            assertTrue(files.noneMatch(p -> p.toString().endsWith(".tmp")),
                "failed report save must clean up its temporary file");
        }
    }

    @Test
    void test_failed_report_move_preserves_previous_report_and_cleans_temp() throws IOException {
        Assumptions.assumeTrue(isWindows(), "file locking prevents replacement only on Windows");
        Path reportFile = saveReport("session-1", "old content");

        try (RandomAccessFile ignored = new RandomAccessFile(reportFile.toFile(), "r")) {
            assertThrows(IOException.class, () -> saveReport("session-1", "new content"));
        }

        assertEquals("old content", Files.readString(reportFile));
        try (var files = Files.list(reportFile.getParent())) {
            assertTrue(files.noneMatch(p -> p.toString().endsWith(".tmp")),
                "failed report save must clean up its temporary file");
        }
    }

    @Test
    void test_find_returns_path_when_file_exists() throws IOException {
        saveReport("session-1", "data");

        assertTrue(workspaceFileStore.find("session-1", FileSlot.REPORT).isPresent());
    }

    @Test
    void test_find_returns_empty_when_file_does_not_exist() {
        assertTrue(workspaceFileStore.find("session-1", FileSlot.REPORT).isEmpty());
    }

    @Test
    void test_find_does_not_return_a_directory() throws IOException {
        Path directory = workspaceFileStore.root().resolve("session-1").resolve(FileSlot.REPORT.filename());
        Files.createDirectories(directory);

        assertTrue(workspaceFileStore.find("session-1", FileSlot.REPORT).isEmpty());
    }

    @Test
    void test_find_returns_empty_after_session_deleted() throws IOException {
        saveReport("session-1", "data");
        workspaceFileStore.deleteSession("session-1");

        assertTrue(workspaceFileStore.find("session-1", FileSlot.REPORT).isEmpty());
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
    void test_promotes_staged_directory() throws IOException {
        Path staged = saveReport("staging-id", "staged report");

        Path promoted = workspaceFileStore.promoteStagedDir("staging-id", "final-id");

        assertEquals(workspaceFileStore.root().resolve("final-id"), promoted);
        assertEquals("staged report", Files.readString(promoted.resolve(FileSlot.REPORT.filename())));
        assertFalse(Files.exists(staged));
    }

    @Test
    void test_promote_rejects_existing_target_and_preserves_both_directories() throws IOException {
        Path staged = saveReport("staging-id", "staged report");
        Path target = saveReport("final-id", "existing report");

        assertThrows(IOException.class, () -> workspaceFileStore.promoteStagedDir("staging-id", "final-id"));

        assertTrue(Files.isRegularFile(staged));
        assertEquals("staged report", Files.readString(staged));
        assertTrue(Files.isRegularFile(target));
        assertEquals("existing report", Files.readString(target));
    }

    @Test
    void test_failed_promotion_of_missing_staging_dir_does_not_create_final_directory() {
        assertThrows(IOException.class, () -> workspaceFileStore.promoteStagedDir("missing-staging", "final-id"));
        assertFalse(Files.exists(workspaceFileStore.root().resolve("final-id")));
    }

    @Test
    void test_self_promotion_does_not_destroy_staged_data() throws IOException {
        saveReport("same-id", "important data");

        assertThrows(IOException.class, () -> workspaceFileStore.promoteStagedDir("same-id", "same-id"));

        Path dir = workspaceFileStore.root().resolve("same-id");
        assertTrue(Files.isDirectory(dir));
        assertEquals("important data", Files.readString(dir.resolve(FileSlot.REPORT.filename())));
    }

    @Test
    void test_concurrent_promotions_to_same_target_do_not_overwrite() throws Exception {
        saveReport("staging-a", "A");
        saveReport("staging-b", "B");

        CountDownLatch start = new CountDownLatch(1);
        AtomicInteger successes = new AtomicInteger();
        AtomicInteger failures = new AtomicInteger();
        ExecutorService executor = Executors.newFixedThreadPool(2);

        try {
            List<Future<?>> futures = new ArrayList<>();
            for (String staging : List.of("staging-a", "staging-b")) {
                futures.add(executor.submit(() -> {
                    try {
                        start.await();
                        workspaceFileStore.promoteStagedDir(staging, "final");
                        successes.incrementAndGet();
                    } catch (IOException e) {
                        failures.incrementAndGet();
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                        failures.incrementAndGet();
                    }
                }));
            }

            start.countDown();
            for (Future<?> future : futures) {
                future.get(10, TimeUnit.SECONDS);
            }
        } finally {
            executor.shutdownNow();
        }

        assertEquals(1, successes.get(), "exactly one promotion should win");
        assertEquals(1, failures.get(), "exactly one promotion should fail");

        Path promoted = workspaceFileStore.root().resolve("final").resolve(FileSlot.REPORT.filename());
        String content = Files.readString(promoted);
        assertTrue(content.equals("A") || content.equals("B"), "unexpected promoted content: " + content);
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
        saveReport("s", "data");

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
    void test_save_report_after_close_throws() {
        workspaceFileStore.close();

        assertThrows(IllegalStateException.class, () -> saveReportUnchecked("s"));
    }

    @Test
    void test_find_after_close_throws() {
        workspaceFileStore.close();

        assertThrows(IllegalStateException.class,
            () -> workspaceFileStore.find("s", FileSlot.REPORT));
    }

    @Test
    void test_delete_session_after_close_throws() {
        workspaceFileStore.close();

        assertThrows(IllegalStateException.class, () -> workspaceFileStore.deleteSession("s"));
    }

    @Test
    void test_promote_after_close_throws() throws IOException {
        saveReport("staging", "data");
        workspaceFileStore.close();

        assertThrows(IllegalStateException.class, () -> workspaceFileStore.promoteStagedDir("staging", "final"));
    }

    @Test
    void test_owned_temp_folder_registers_shutdown_hook() throws Exception {
        assertNotNull(shutdownHook(workspaceFileStore));
    }

    @Test
    void test_at_path_does_not_register_shutdown_hook() throws Exception {
        Path dir = Files.createTempDirectory("at-path-hook-");
        extraCleanup.add(dir);

        try (WorkspaceFileStore atPath = WorkspaceFileStore.atPath(dir)) {
            assertNull(shutdownHook(atPath));
        }
    }

    @Test
    void test_second_store_for_same_directory_is_rejected() throws IOException {
        Path dir = Files.createTempDirectory("lock-test-");
        extraCleanup.add(dir);

        try (WorkspaceFileStore ignored = WorkspaceFileStore.atPath(dir)) {
            assertThrows(IOException.class, () -> WorkspaceFileStore.atPath(dir));
        }

        try (WorkspaceFileStore reopened = WorkspaceFileStore.atPath(dir)) {
            assertTrue(Files.isDirectory(reopened.root()), "lock must be released on close");
        }
    }

    @Test
    void test_store_lock_is_exclusive_across_processes() throws Exception {
        Path dir = Files.createTempDirectory("lock-process-test-");
        extraCleanup.add(dir);

        try (WorkspaceFileStore ignored = WorkspaceFileStore.atPath(dir)) {
            ProcessResult blocked = runLockProbe(dir);
            assertNotEquals(0, blocked.exitCode(), "second JVM must not acquire a held lock");
            assertTrue(blocked.output().contains("LOCKED"), "unexpected probe output: " + blocked.output());
        }

        ProcessResult acquired = runLockProbe(dir);
        assertEquals(0, acquired.exitCode(), "second JVM must acquire the released lock: " + acquired.output());
        assertTrue(acquired.output().contains("ACQUIRED"), "unexpected probe output: " + acquired.output());
    }

    @Test
    void test_at_path_workspace_does_not_delete_root_on_close() throws IOException {
        Path dir = Files.createTempDirectory("at-path-test-");
        extraCleanup.add(dir);

        Path reportFile;
        try (WorkspaceFileStore atPath = WorkspaceFileStore.atPath(dir)) {
            reportFile = atPath.save("session-1", FileSlot.REPORT, stubSerializer("data"), new AnalysisReport(new ParserInfo()));
        }

        assertTrue(Files.exists(dir), "atPath root must not be deleted on close");
        assertTrue(Files.isRegularFile(reportFile), "saved report must survive close");
        assertEquals("data", Files.readString(reportFile), "saved report content must survive close");
    }

    @Test
    void test_delete_session_propagates_cleanup_failure() throws IOException {
        Assumptions.assumeTrue(isWindows(), "file locking prevents deletion only on Windows");
        Path file = saveReport("locked", "data");

        try (RandomAccessFile ignored = new RandomAccessFile(file.toFile(), "r")) {
            assertThrows(UncheckedIOException.class, () -> workspaceFileStore.deleteSession("locked"));
        }
    }

    @Test
    void test_concurrent_report_saves_to_different_sessions_do_not_interfere() throws Exception {
        int count = 20;
        CountDownLatch ready = new CountDownLatch(count);
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(count);

        try {
            List<Future<?>> futures = new ArrayList<>();
            for (int i = 0; i < count; i++) {
                final String id = "session-" + i;
                final String payload = "content-" + i;
                futures.add(executor.submit(() -> {
                    ready.countDown();
                    start.await();
                    saveReport(id, payload);
                    return null;
                }));
            }

            assertTrue(ready.await(5, TimeUnit.SECONDS), "workers did not start");
            start.countDown();
            for (Future<?> future : futures) {
                future.get(15, TimeUnit.SECONDS);
            }
        } finally {
            executor.shutdownNow();
        }

        for (int i = 0; i < count; i++) {
            Path reportFile = workspaceFileStore.root().resolve("session-" + i).resolve(FileSlot.REPORT.filename());
            assertEquals("content-" + i, Files.readString(reportFile), "session-" + i + " content was corrupted");
        }
    }

    @Test
    void test_concurrent_report_saves_to_same_session_leave_file_consistent() throws Exception {
        int rounds = 50;
        ExecutorService executor = Executors.newFixedThreadPool(2);

        try {
            for (int round = 0; round < rounds; round++) {
                CountDownLatch start = new CountDownLatch(1);
                List<Future<?>> futures = new ArrayList<>();

                for (String payload : List.of("AAAAA", "BBBBB")) {
                    futures.add(executor.submit(() -> {
                        start.await();
                        saveReport("race-session", payload);
                        return null;
                    }));
                }

                start.countDown();
                for (Future<?> future : futures) {
                    future.get(10, TimeUnit.SECONDS);
                }

                String result = Files.readString(
                    workspaceFileStore.root().resolve("race-session").resolve(FileSlot.REPORT.filename()));
                assertTrue(result.equals("AAAAA") || result.equals("BBBBB"),
                    "round " + round + ": torn write: [" + result + "]");
            }
        } finally {
            executor.shutdownNow();
        }
    }

    private Path saveReport(String sessionId, String payload) throws IOException {
        return workspaceFileStore.save(sessionId, FileSlot.REPORT, stubSerializer(payload), new AnalysisReport(new ParserInfo()));
    }

    private void saveReportUnchecked(String sessionId) {
        try {
            saveReport(sessionId, "x");
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }

    private void failingReportSave() throws IOException {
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
        workspaceFileStore.save("session-1", FileSlot.REPORT, failing, new AnalysisReport(new ParserInfo()));
    }

    private void runtimeFailingReportSave() throws IOException {
        ReportSerializer failing = new ReportSerializer() {
            @Override
            public void write(AnalysisReport report, OutputStream out) throws IOException {
                out.write("part".getBytes(StandardCharsets.UTF_8));
                out.flush();
                throw new IllegalStateException("simulated serializer failure");
            }

            @Override
            public AnalysisReport read(InputStream in) throws IOException {
                throw new IOException("not supported in test");
            }
        };
        workspaceFileStore.save("session-1", FileSlot.REPORT, failing, new AnalysisReport(new ParserInfo()));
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

    private Path externalPath(String label) {
        Path path = workspaceFileStore.root().getParent().resolve("workspace-test-" + label + "-" + UUID.randomUUID());
        extraCleanup.add(path);
        return path;
    }

    private static Thread shutdownHook(WorkspaceFileStore store) throws Exception {
        Field field = WorkspaceFileStore.class.getDeclaredField("shutdownHook");
        field.setAccessible(true);
        return (Thread) field.get(store);
    }

    private static boolean isWindows() {
        return System.getProperty("os.name").toLowerCase(Locale.ROOT).contains("win");
    }

    private static ProcessResult runLockProbe(Path dir) throws Exception {
        String java = Path.of(System.getProperty("java.home"), "bin", isWindows() ? "java.exe" : "java").toString();
        Process process = new ProcessBuilder(
            java, "-cp", System.getProperty("java.class.path"), LockProbe.class.getName(), dir.toString())
            .redirectErrorStream(true)
            .start();

        boolean finished = process.waitFor(30, TimeUnit.SECONDS);
        if (!finished) {
            process.destroyForcibly();
            String output = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
            fail("lock probe did not finish: " + output);
        }
        String output = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        return new ProcessResult(process.exitValue(), output);
    }

    private record ProcessResult(int exitCode, String output) {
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

package com.observe.session.file_store;

import com.observe.domain.analysis.model.AnalysisReport;
import com.observe.domain.analysis.model.ParserInfo;
import com.observe.domain.session.file_store.FileSlot;
import com.observe.domain.session.file_store.SessionFileStore;
import com.observe.domain.session.serialization.JavaReportSerializer;
import lombok.extern.slf4j.Slf4j;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.io.RandomAccessFile;
import java.io.UncheckedIOException;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.*;

import static org.junit.jupiter.api.Assertions.*;

@Slf4j
class SessionFileStoreTest {

    private SessionFileStore sessionFileStore;
    private final List<Path> extraCleanup = new ArrayList<>();

    @BeforeEach
    void setUp() throws IOException {
        sessionFileStore = SessionFileStore.initTempFolder();
    }

    @AfterEach
    void tearDown() {
        try {
            sessionFileStore.close();
        } catch (Exception e) {
            log.error("Failed to close SessionFileStore in teardown", e);
        }
        extraCleanup.forEach(SessionFileStoreTest::deleteRecursively);
    }

    @Test
    void test_saves_report_inside_session_directory() throws IOException {
        Path result = saveReport("session-1", "hello hotspot");

        assertEquals(sessionFileStore.root().resolve("session-1").resolve(FileSlot.REPORT.filename()), result);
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
        info.getParseErrors().add("unrecognized tag");
        AnalysisReport report = AnalysisReport.builder().parserInfo(info).build();

        JavaReportSerializer serializer = new JavaReportSerializer();
        Path file = sessionFileStore.write("session-ser", FileSlot.REPORT,
            out -> serializer.write(report, out));

        assertEquals(sessionFileStore.root().resolve("session-ser").resolve("report.ser"), file);
        try (InputStream in = Files.newInputStream(file)) {
            AnalysisReport restored = serializer.read(in);
            // The in-memory report has null parser metadata until the extractor
            // fills it; readObject normalizes the required non-null fields, so
            // compare the stored values field-by-field instead of by equality.
            assertEquals("hotspot.log", restored.getParserInfo().getLogFile());
            assertEquals(List.of("unrecognized tag"), restored.getParserInfo().getParseErrors());
            assertEquals("Unknown", restored.getParserInfo().getParserName());
            assertEquals("Unknown", restored.getParserInfo().getParserVersion());
            assertEquals("Unknown", restored.getParserInfo().getLogFormat());
        }
    }

    @Test
    void test_failed_report_save_does_not_corrupt_previous_file() throws IOException {
        Path reportFile = saveReport("session-1", "old content");

        assertThrows(IOException.class, this::failingWrite);
        assertEquals("old content", Files.readString(reportFile));
    }

    @Test
    void test_failed_report_save_does_not_leave_temp_file() throws IOException {
        Path sessionDir = sessionFileStore.root().resolve("session-1");

        assertThrows(IOException.class, this::failingWrite);

        assertTrue(Files.isDirectory(sessionDir), "session directory must exist after the failed save");
        try (var files = Files.list(sessionDir)) {
            assertTrue(files.noneMatch(p -> p.toString().endsWith(".tmp")),
                "failed report save must clean up its temporary file");
        }
    }

    @Test
    void test_runtime_failure_during_report_save_preserves_previous_report_and_cleans_temp() throws IOException {
        Path reportFile = saveReport("session-1", "old content");

        assertThrows(IllegalStateException.class, this::runtimeFailingWrite);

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

        assertTrue(sessionFileStore.find("session-1", FileSlot.REPORT).isPresent());
    }

    @Test
    void test_find_returns_empty_when_file_does_not_exist() {
        assertTrue(sessionFileStore.find("session-1", FileSlot.REPORT).isEmpty());
    }

    @Test
    void test_find_does_not_return_a_directory() throws IOException {
        Path directory = sessionFileStore.root().resolve("session-1").resolve(FileSlot.REPORT.filename());
        Files.createDirectories(directory);

        assertTrue(sessionFileStore.find("session-1", FileSlot.REPORT).isEmpty());
    }

    @Test
    void test_find_returns_empty_after_session_deleted() throws IOException {
        saveReport("session-1", "data");
        sessionFileStore.delete("session-1");

        assertTrue(sessionFileStore.find("session-1", FileSlot.REPORT).isEmpty());
    }

    @Test
    void test_delete_nonexistent_session_is_a_safe_no_op() {
        assertDoesNotThrow(() -> sessionFileStore.delete("does-not-exist"));
    }

    @Test
    void test_delete_session_cannot_escape_workspace_via_absolute_path() throws IOException {
        Path outside = externalPath("delete-outside");
        Files.createDirectories(outside);
        Files.writeString(outside.resolve("sentinel.txt"), "do not delete");

        assertThrows(IllegalArgumentException.class, () -> sessionFileStore.delete(outside.toString()));
        assertTrue(Files.exists(outside.resolve("sentinel.txt")));
    }

    @Test
    void test_delete_session_cannot_escape_workspace_via_traversal() throws IOException {
        Path outside = externalPath("delete-traversal");
        Files.createDirectories(outside);
        Files.writeString(outside.resolve("sentinel.txt"), "do not delete");

        assertThrows(IllegalArgumentException.class, () -> sessionFileStore.delete("../" + outside.getFileName()));
        assertTrue(Files.exists(outside.resolve("sentinel.txt")));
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
        Path outside = sessionFileStore.root().getParent().resolve(escapedId.substring("../".length()));
        extraCleanup.add(outside);

        assertThrows(IllegalArgumentException.class, () -> saveReportUnchecked(escapedId));
        assertFalse(Files.exists(outside.resolve(FileSlot.REPORT.filename())));
    }

    @Test
    void test_close_deletes_temp_folder_and_all_contents() throws IOException {
        Path root = sessionFileStore.root();
        saveReport("s", "data");

        sessionFileStore.close();

        assertFalse(Files.exists(root));
    }

    @Test
    void test_close_is_idempotent() {
        assertDoesNotThrow(() -> {
            sessionFileStore.close();
            sessionFileStore.close();
            sessionFileStore.close();
        });
    }

    @Test
    void test_save_report_after_close_throws() {
        sessionFileStore.close();

        assertThrows(IllegalStateException.class, () -> saveReportUnchecked("s"));
    }

    @Test
    void test_find_after_close_throws() {
        sessionFileStore.close();

        assertThrows(IllegalStateException.class, () -> sessionFileStore.find("s", FileSlot.REPORT));
    }

    @Test
    void test_delete_session_after_close_throws() {
        sessionFileStore.close();

        assertThrows(IllegalStateException.class, () -> sessionFileStore.delete("s"));
    }

    @Test
    void test_owned_temp_folder_registers_shutdown_hook() throws Exception {
        assertNotNull(shutdownHook(sessionFileStore));
    }

    @Test
    void test_at_path_does_not_register_shutdown_hook() throws Exception {
        Path dir = Files.createTempDirectory("at-path-hook-");
        extraCleanup.add(dir);

        try (SessionFileStore atPath = SessionFileStore.atPath(dir)) {
            assertNull(shutdownHook(atPath));
        }
    }

    @Test
    void test_second_store_for_same_directory_is_rejected() throws IOException {
        Path dir = Files.createTempDirectory("lock-test-");
        extraCleanup.add(dir);

        try (SessionFileStore ignored = SessionFileStore.atPath(dir)) {
            assertThrows(IOException.class, () -> {
                try (SessionFileStore ignored1 = SessionFileStore.atPath(dir)) {
                    fail("Expected IOException — second store acquired the lock");
                }
            });
        }

        try (SessionFileStore reopened = SessionFileStore.atPath(dir)) {
            assertTrue(Files.isDirectory(reopened.root()), "lock must be released on close");
        }
    }

    @Test
    void test_store_lock_is_exclusive_across_processes() throws Exception {
        Path dir = Files.createTempDirectory("lock-process-test-");
        extraCleanup.add(dir);

        try (SessionFileStore ignored = SessionFileStore.atPath(dir)) {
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
        try (SessionFileStore atPath = SessionFileStore.atPath(dir)) {
            reportFile = atPath.write("session-1", FileSlot.REPORT,
                out -> out.write("data".getBytes(StandardCharsets.UTF_8)));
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
            assertThrows(UncheckedIOException.class, () -> sessionFileStore.delete("locked"));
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
            Path reportFile = sessionFileStore.root().resolve("session-" + i).resolve(FileSlot.REPORT.filename());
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
                    sessionFileStore.root().resolve("race-session").resolve(FileSlot.REPORT.filename()));
                assertTrue(result.equals("AAAAA") || result.equals("BBBBB"),
                    "round " + round + ": torn write: [" + result + "]");
            }
        } finally {
            executor.shutdownNow();
        }
    }

    // --- Helpers ---

    private Path saveReport(String sessionId, String payload) throws IOException {
        byte[] bytes = payload.getBytes(StandardCharsets.UTF_8);
        return sessionFileStore.write(sessionId, FileSlot.REPORT, out -> out.write(bytes));
    }

    private void saveReportUnchecked(String sessionId) {
        try {
            saveReport(sessionId, "x");
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }

    private void failingWrite() throws IOException {
        sessionFileStore.write("session-1", FileSlot.REPORT, out -> {
            out.write("part".getBytes(StandardCharsets.UTF_8));
            out.flush();
            throw new IOException("simulated mid-stream failure");
        });
    }

    private void runtimeFailingWrite() throws IOException {
        sessionFileStore.write("session-1", FileSlot.REPORT, out -> {
            out.write("part".getBytes(StandardCharsets.UTF_8));
            out.flush();
            throw new IllegalStateException("simulated serializer failure");
        });
    }

    private Path externalPath(String label) {
        Path path = sessionFileStore.root().getParent().resolve("workspace-test-" + label + "-" + UUID.randomUUID());
        extraCleanup.add(path);
        return path;
    }

    // Reflection is the only way to verify the hook without triggering it.
    private static Thread shutdownHook(SessionFileStore store) throws Exception {
        Field field = SessionFileStore.class.getDeclaredField("shutdownHook");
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
                    } catch (IOException e) {
                        log.error("Failed to delete: {}", path, e);
                    }
                });
        } catch (IOException e) {
            log.error("Failed to traverse for deletion: {}", dir, e);
        }
    }
}

package com.observe.shared;

import com.observe.domain.analysis.model.AnalysisReport;
import com.observe.domain.session.file_store.FileSlot;
import com.observe.domain.session.file_store.SessionFileStore;
import com.observe.domain.session.model.Session;
import com.observe.domain.session.repository.SessionRepository;
import com.observe.domain.session.serialization.ReportSerializer;
import lombok.extern.slf4j.Slf4j;

import java.io.BufferedInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Stream;

/**
 * Repairs database/filesystem inconsistencies at startup.
 *
 * <p>The database row is the source of truth; the filesystem is repaired to
 * match it, never the other way round — except for {@code DONE} sessions whose
 * report is missing or unreadable, where the row itself is the lie and is
 * moved to {@code FAILED} (re-upload is the only recovery, the source log is
 * not stored).
 *
 * <ul>
 *   <li>orphaned session directories (no database row) are deleted;</li>
 *   <li>leftover {@code *.tmp} files from atomic writes are deleted;</li>
 *   <li>sessions left in {@code RUNNING} by a crash are marked {@code FAILED};</li>
 *   <li>{@code DONE} sessions with a missing or corrupt report are marked
 *       {@code FAILED}/{@code ERROR} so the API stops claiming a report;</li>
 *   <li>report files attached to non-{@code DONE} sessions are deleted (the
 *       row is authoritative; the next upload overwrites them anyway).</li>
 * </ul>
 *
 * <p>Reconciliation never fails startup: every phase logs and continues, and
 * {@link #run()} always returns a summary of what was done.
 */
@Slf4j
public final class StartupReconciliation {

    public record Report(int sessionsScanned, int orphanDirsRemoved, int tempFilesRemoved, int sessionsMarkedFailed) {
    }

    private final SessionRepository sessions;
    private final SessionFileStore store;
    private final ReportSerializer serializer;

    public StartupReconciliation(SessionRepository sessions, SessionFileStore store, ReportSerializer serializer) {
        this.sessions = Objects.requireNonNull(sessions, "sessions");
        this.store = Objects.requireNonNull(store, "store");
        this.serializer = Objects.requireNonNull(serializer, "serializer");
    }

    public Report run() {
        List<Session> all;
        try {
            all = sessions.findAll();
        } catch (RuntimeException e) {
            log.error("Startup reconciliation aborted: sessions could not be listed", e);
            return new Report(0, 0, 0, 0);
        }

        Set<String> knownIds = new HashSet<>();
        for (Session session : all) {
            knownIds.add(session.getId().toString());
        }

        int orphans = removeOrphanSessionDirs(knownIds);
        int tmps = removeTempFiles();

        int markedFailed = 0;
        for (Session session : all) {
            if (repairSession(session)) {
                markedFailed++;
            }
        }

        Report report = new Report(all.size(), orphans, tmps, markedFailed);
        log.info("Startup reconciliation done: sessions={}, orphanDirsRemoved={}, tempFilesRemoved={}, sessionsMarkedFailed={}",
            report.sessionsScanned(), report.orphanDirsRemoved(), report.tempFilesRemoved(), report.sessionsMarkedFailed());
        return report;
    }

    private int removeOrphanSessionDirs(Set<String> knownIds) {
        int removed = 0;
        try (Stream<Path> entries = Files.list(store.root())) {
            for (Path entry : (Iterable<Path>) entries::iterator) {
                if (!Files.isDirectory(entry)) {
                    continue;
                }
                String name = entry.getFileName().toString();
                if (knownIds.contains(name)) {
                    continue;
                }
                log.info("Removing orphaned session directory (no database row): {}", name);
                try {
                    store.delete(name);
                    removed++;
                } catch (RuntimeException e) {
                    log.warn("Failed to remove orphaned session directory: {}", name, e);
                }
            }
        } catch (IOException e) {
            log.error("Failed to scan workspace store root: {}", store.root(), e);
        }
        return removed;
    }

    private int removeTempFiles() {
        int removed = 0;
        try (Stream<Path> walk = Files.walk(store.root())) {
            for (Path path : (Iterable<Path>) walk::iterator) {
                if (Files.isRegularFile(path) && path.getFileName().toString().endsWith(".tmp")) {
                    log.info("Removing leftover temporary file: {}", store.root().relativize(path));
                    try {
                        if (Files.deleteIfExists(path)) {
                            removed++;
                        }
                    } catch (IOException e) {
                        log.warn("Failed to remove temporary file: {}", path, e);
                    }
                }
            }
        } catch (IOException e) {
            log.error("Failed to scan workspace store for temporary files: {}", store.root(), e);
        }
        return removed;
    }

    /**
     * @return true when the session was moved to FAILED
     */
    private boolean repairSession(Session session) {
        String sessionId = session.getId().toString();

        if (session.getState() == Session.State.RUNNING) {
            boolean marked = markFailed(session, "upload was interrupted by restart");
            store.find(sessionId, FileSlot.REPORT).ifPresent(path -> removeReportFile(session, path));
            return marked;
        }

        Path reportFile = store.find(sessionId, FileSlot.REPORT).orElse(null);

        if (session.getState() == Session.State.DONE) {
            if (reportFile == null) {
                return markFailed(session, "DONE session has no report file");
            }

            String reason;
            try (InputStream in = new BufferedInputStream(Files.newInputStream(reportFile))) {
                AnalysisReport report = serializer.read(in);
                if (report != null && report.getParserInfo() != null) {
                    return false;
                }
                reason = report == null ? "report is null" : "report has no parser info";
            } catch (Exception e) {
                reason = "report could not be read: " + e;
            }

            boolean marked = markFailed(session, reason);
            if (marked) {
                removeReportFile(session, reportFile);
            }
            return marked;
        }

        if (reportFile != null) {
            removeReportFile(session, reportFile);
        }
        return false;
    }

    private static void removeReportFile(Session session, Path reportFile) {
        log.info("Removing report file: sessionId={}, state={}", session.getId(), session.getState());

        try {
            Files.deleteIfExists(reportFile);
        } catch (IOException e) {
            log.warn("Failed to remove stray report file: sessionId={}", session.getId(), e);
        }
    }

    private boolean markFailed(Session session, String reason) {
        log.warn("Marking session FAILED: sessionId={}, state={}, reason={}",
            session.getId(), session.getState(), reason);
        try {
            if (sessions.update(session.failed()).isEmpty()) {
                log.warn("Session disappeared before it could be marked FAILED: sessionId={}", session.getId());
                return false;
            }
            return true;
        } catch (RuntimeException e) {
            log.error("Failed to mark session FAILED: sessionId={}", session.getId(), e);
            return false;
        }
    }
}

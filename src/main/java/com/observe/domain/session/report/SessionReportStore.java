package com.observe.domain.session.report;

import com.observe.domain.analysis.model.AnalysisReport;
import com.observe.domain.session.file_store.FileSlot;
import com.observe.domain.session.file_store.SessionFileStore;
import com.observe.domain.session.serialization.ReportSerializer;

import java.io.BufferedInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Objects;
import java.util.Optional;

/**
 * Stores the serialized analysis report for a session on the filesystem.
 */
public final class SessionReportStore {

    private final SessionFileStore files;
    private final ReportSerializer serializer;

    public SessionReportStore(SessionFileStore files, ReportSerializer serializer) {
        this.files = Objects.requireNonNull(files, "files");
        this.serializer = Objects.requireNonNull(serializer, "serializer");
    }

    public long write(String sessionId, AnalysisReport report) throws IOException {
        Path reportFile = files.write(
            sessionId,
            FileSlot.REPORT,
            out -> serializer.write(report, out)
        );
        return Files.size(reportFile);
    }

    public Optional<AnalysisReport> read(String sessionId) throws IOException {
        Optional<Path> reportFile = files.find(sessionId, FileSlot.REPORT);
        if (reportFile.isEmpty()) {
            return Optional.empty();
        }

        try (InputStream in = new BufferedInputStream(Files.newInputStream(reportFile.get()))) {
            return Optional.ofNullable(serializer.read(in));
        }
    }

    public void delete(String sessionId) {
        files.delete(sessionId);
    }
}

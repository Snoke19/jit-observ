package com.observe.workspace.file_store.serialization;

import com.observe.analysis.model.AnalysisReport;

import java.io.*;

/**
 * Persists the report as the Java object graph itself using the JDK's
 * {@link ObjectOutputStream} format.
 */
public final class JavaReportSerializer implements ReportSerializer {

    /**
     * Report files are server-written, but they live in a data directory that
     * may be writable by other local processes or restored from a backup, so
     * only report classes and the collections they contain may be instantiated.
     */
    private static final ObjectInputFilter FILTER = ObjectInputFilter.Config.createFilter(
        "maxdepth=64;maxrefs=10000000;maxarray=1000000;com.observe.**;java.lang.**;java.util.**;**[**;!*");

    @Override
    public void write(AnalysisReport report, OutputStream out) throws IOException {
        ObjectOutputStream objectOut = new ObjectOutputStream(out);
        objectOut.writeObject(report);
        objectOut.flush();
    }

    @Override
    public AnalysisReport read(InputStream in) throws IOException {
        ObjectInputStream objectIn = new ObjectInputStream(in);
        objectIn.setObjectInputFilter(FILTER);
        Object value;

        try {
            value = objectIn.readObject();
        } catch (ClassNotFoundException e) {
            throw new IOException("Report class not found", e);
        }

        if (!(value instanceof AnalysisReport report)) {
            throw new IOException("Not a report file: " + (value == null ? "null" : value.getClass().getName()));
        }

        return report;
    }
}

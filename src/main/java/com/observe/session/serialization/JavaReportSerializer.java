package com.observe.session.serialization;

import com.observe.analysis.model.AnalysisReport;

import java.io.*;

public final class JavaReportSerializer implements ReportSerializer {

    /**
     * Upper bound for a report file. Reports from the current 100 MiB upload
     * limit contain parser metadata only, so this leaves ample headroom while
     * still rejecting a corrupted or hostile stream before it exhausts memory.
     */
    private static final long MAX_REPORT_BYTES = 64L * 1024 * 1024;

    /**
     * Report files are server-written, but they live in a data directory that
     * may be writable by other local processes or restored from a backup, so
     * only the report model and the JDK types it actually uses may be read.
     */
    private static final ObjectInputFilter FILTER = createFilter(MAX_REPORT_BYTES);

    public static ObjectInputFilter createFilter(long maxBytes) {
        // Keep this list in sync with the report model: it currently uses only
        // ArrayList, String and Object arrays on top of the three model classes.
        return ObjectInputFilter.Config.createFilter(
            "maxbytes=" + maxBytes + ";maxdepth=64;maxrefs=10000000;maxarray=1000000;"
                + "com.observe.analysis.model.AnalysisReport;"
                + "com.observe.analysis.model.ParserInfo;"
                + "com.observe.analysis.model.HeaderLine;"
                + "java.util.ArrayList;java.lang.String;java.lang.Object;"
                + "!*");
    }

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

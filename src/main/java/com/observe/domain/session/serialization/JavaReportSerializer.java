package com.observe.domain.session.serialization;

import com.observe.domain.analysis.model.AnalysisReport;

import java.io.*;

public final class JavaReportSerializer implements ReportSerializer {

    /**
     * Upper bound for a report file, enforced on write and on read. Reports from
     * the current 100 MiB upload limit contain parser metadata only, so this
     * leaves ample headroom while still rejecting a corrupted or hostile stream
     * before it exhausts memory. Writing and reading share the limit so a report
     * accepted by an upload can always be read back.
     */
    private static final long MAX_REPORT_BYTES = 64L * 1024 * 1024;

    private final long maxReportBytes;

    /**
     * Report files are server-written, but they live in a data directory that
     * may be writable by other local processes or restored from a backup, so
     * only the report model and the JDK types it actually uses may be read.
     */
    private final ObjectInputFilter filter;

    public JavaReportSerializer() {
        this(MAX_REPORT_BYTES);
    }

    /**
     * Visible for tests, which exercise the limit with a small report instead of
     * allocating a 64 MiB one.
     */
    public JavaReportSerializer(long maxReportBytes) {
        this.maxReportBytes = maxReportBytes;
        this.filter = createFilter(maxReportBytes);
    }

    public static ObjectInputFilter createFilter(long maxBytes) {
        // Keep this list in sync with the report model: it currently uses only
        // ArrayList, String and Object arrays on top of the model classes.
        // HeaderLine is no longer written by the current model, but older
        // report.ser streams still reference it, so it must stay readable.
        return ObjectInputFilter.Config.createFilter(
            "maxbytes=" + maxBytes + ";maxdepth=64;maxrefs=10000000;maxarray=1000000;"
                + "com.observe.domain.analysis.model.AnalysisReport;"
                + "com.observe.domain.analysis.model.ParserInfo;"
                + "com.observe.domain.analysis.model.methods.CompilationEntry;"
                + "com.observe.domain.analysis.model.methods.CompiledMethodInfo;"
                + "com.observe.domain.analysis.model.methods.CompiledMethodsExtractor;"
                + "com.observe.domain.analysis.model.methods.CompiledMethodsInfo;"
                + "com.observe.domain.analysis.model.methods.InlineSummary;"
                + "com.observe.domain.analysis.model.methods.LifecycleSupplement;"
                + "com.observe.domain.analysis.model.methods.LifecycleView;"
                + "com.observe.domain.analysis.model.methods.TagValues;"
                + "com.observe.domain.analysis.model.HeaderLine;"
                + "java.util.ArrayList;java.lang.String;java.lang.Object;"
                + "!*");
    }

    @Override
    public void write(AnalysisReport report, OutputStream out) throws IOException {
        ObjectOutputStream objectOut = new ObjectOutputStream(new SizeLimitedOutputStream(out, maxReportBytes));
        objectOut.writeObject(report);
        objectOut.flush();
    }

    @Override
    public AnalysisReport read(InputStream in) throws IOException {
        ObjectInputStream objectIn = new ObjectInputStream(in);
        objectIn.setObjectInputFilter(filter);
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

    private static final class SizeLimitedOutputStream extends FilterOutputStream {

        private final long maxBytes;
        private long written;

        SizeLimitedOutputStream(OutputStream out, long maxBytes) {
            super(out);
            this.maxBytes = maxBytes;
        }

        @Override
        public void write(int b) throws IOException {
            count(1);
            out.write(b);
        }

        @Override
        public void write(byte[] bytes, int offset, int length) throws IOException {
            count(length);
            out.write(bytes, offset, length);
        }

        private void count(int bytes) throws IOException {
            written += bytes;

            if (written > maxBytes) {
                throw new IOException("Report exceeds maximum size of " + maxBytes + " bytes");
            }
        }
    }
}

package com.observe.domain.session.serialization;

import com.observe.domain.analysis.model.AnalysisReport;

import java.io.*;

public final class JavaReportSerializer implements ReportSerializer {

    private static final long MAX_REPORT_BYTES = 64L * 1024 * 1024;

    private final long maxReportBytes;
    private final ObjectInputFilter filter;

    public JavaReportSerializer() {
        this(MAX_REPORT_BYTES);
    }

    public JavaReportSerializer(long maxReportBytes) {
        this.maxReportBytes = maxReportBytes;
        this.filter = createFilter(maxReportBytes);
    }

    public static ObjectInputFilter createFilter(long maxBytes) {
        return ObjectInputFilter.Config.createFilter(
            "maxbytes=" + maxBytes + ";maxdepth=64;maxrefs=10000000;maxarray=1000000;"
                + "com.observe.domain.analysis.model.AnalysisReport;"
                + "com.observe.domain.analysis.model.ParserInfo;"
                + "com.observe.domain.analysis.model.methods.CompilationEntry;"
                + "com.observe.domain.analysis.model.methods.CompiledMethodInfo;"
                + "com.observe.domain.analysis.model.methods.CompiledMethodsInfo;"
                + "com.observe.domain.analysis.model.methods.InlineSummary;"
                + "com.observe.domain.analysis.model.methods.LifecycleView;"
                + "com.observe.domain.analysis.model.HeaderLine;"
                + "java.util.ArrayList;java.util.HashMap;java.lang.String;java.lang.Object;"
                + "java.lang.Integer;java.lang.Long;java.lang.Double;java.lang.Boolean;java.lang.Number;"
                + "!*"
        );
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

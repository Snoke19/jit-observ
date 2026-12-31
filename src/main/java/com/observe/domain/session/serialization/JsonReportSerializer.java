package com.observe.domain.session.serialization;

import com.fasterxml.jackson.core.JsonGenerator;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.json.JsonMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.observe.domain.jitlog.AnalysisReport;
import org.jetbrains.annotations.NotNull;

import java.io.*;

public final class JsonReportSerializer implements ReportSerializer {

    private static final long MAX_REPORT_BYTES = 64L * 1024 * 1024;

    private final long maxReportBytes;
    private final ObjectMapper objectMapper;

    public JsonReportSerializer() {
        this(MAX_REPORT_BYTES);
    }

    public JsonReportSerializer(long maxReportBytes) {
        if (maxReportBytes <= 0 || maxReportBytes >= Integer.MAX_VALUE) {
            throw new IllegalArgumentException(
                "maxReportBytes must be positive and less than Integer.MAX_VALUE"
            );
        }

        this.maxReportBytes = maxReportBytes;
        this.objectMapper = createObjectMapper();
    }

    private static ObjectMapper createObjectMapper() {
        return JsonMapper.builder()
            .addModule(new JavaTimeModule())
            .disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
            .enable(DeserializationFeature.READ_UNKNOWN_ENUM_VALUES_AS_NULL)
            .build();
    }

    @Override
    public void write(AnalysisReport report, OutputStream out) throws IOException {
        try (JsonGenerator generator = objectMapper.getFactory().createGenerator(
            new SizeLimitedOutputStream(out, maxReportBytes)
        )) {
            generator.disable(JsonGenerator.Feature.AUTO_CLOSE_TARGET);
            generator.writeObject(report);
            generator.flush();
        }
    }

    @Override
    public AnalysisReport read(InputStream in) throws IOException {
        InputStream limited = new SizeLimitedInputStream(in, maxReportBytes);
        return objectMapper.readValue(new NonClosingInputStream(limited), AnalysisReport.class);
    }

    private static final class NonClosingInputStream extends FilterInputStream {

        private NonClosingInputStream(InputStream in) {
            super(in);
        }

        @Override
        public void close() {
            // Do not close the caller's stream.
        }
    }

    private static final class SizeLimitedOutputStream extends FilterOutputStream {

        private final long maxBytes;
        private long written;

        private SizeLimitedOutputStream(OutputStream out, long maxBytes) {
            super(out);
            this.maxBytes = maxBytes;
        }

        @Override
        public void write(int b) throws IOException {
            count(1);
            out.write(b);
        }

        @Override
        public void write(@NotNull byte[] bytes, int offset, int length) throws IOException {
            count(length);
            out.write(bytes, offset, length);
        }

        private void count(int bytes) throws IOException {
            if (bytes > maxBytes - written) {
                throw new IOException(
                    "Report exceeds maximum size of " + maxBytes + " bytes"
                );
            }

            written += bytes;
        }
    }

    private static final class SizeLimitedInputStream extends FilterInputStream {

        private final long maxBytes;
        private long read;

        private SizeLimitedInputStream(InputStream in, long maxBytes) {
            super(in);
            this.maxBytes = maxBytes;
        }

        @Override
        public int read() throws IOException {
            if (read >= maxBytes) {
                throw new IOException("Report exceeds maximum size of " + maxBytes + " bytes");
            }

            int b = super.read();
            if (b != -1) {
                read++;
            }

            return b;
        }

        @Override
        public int read(@NotNull byte[] bytes, int offset, int length) throws IOException {
            if (read >= maxBytes) {
                throw new IOException("Report exceeds maximum size of " + maxBytes + " bytes");
            }

            int remaining = (int) (maxBytes - read);
            int toRead = Math.min(length, remaining);
            int n = super.read(bytes, offset, toRead);
            if (n != -1) {
                read += n;
            }

            return n;
        }
    }
}

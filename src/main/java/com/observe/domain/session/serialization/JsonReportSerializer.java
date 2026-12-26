
package com.observe.domain.session.serialization;

import com.fasterxml.jackson.core.JsonGenerator;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.json.JsonMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.observe.domain.jitlog.parser.AnalysisReport;
import org.jetbrains.annotations.NotNull;

import java.io.FilterOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;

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
        byte[] data = in.readNBytes((int) maxReportBytes + 1);

        if (data.length > maxReportBytes) {
            throw new IOException(
                "Report exceeds maximum size of " + maxReportBytes + " bytes"
            );
        }

        return objectMapper.readValue(data, AnalysisReport.class);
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
}

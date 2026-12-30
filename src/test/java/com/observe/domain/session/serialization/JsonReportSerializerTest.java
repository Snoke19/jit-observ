package com.observe.domain.session.serialization;

import com.observe.domain.compiled_methods.model.CompilationKind;
import com.observe.domain.compiled_methods.model.Compiler;
import com.observe.domain.compiled_methods.model.Level;
import com.observe.domain.jitlog.AnalysisReport;
import com.observe.domain.jitlog.CodeCacheEventInfo;
import com.observe.domain.jitlog.CompilationTimelineEvent;
import com.observe.domain.jitlog.ParserInfo;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("JavaReportSerializer round-trip")
class JsonReportSerializerTest {

    private static final UUID METHOD_ID = UUID.fromString("7f2c5ad8-5cc4-4d86-b53b-92dc75432a10");
    private final JsonReportSerializer serializer = new JsonReportSerializer();

    private static ParserInfo completeParserInfo() {
        ParserInfo info = new ParserInfo();
        info.setLogFile("hotspot.log");
        info.setMainClass("com.example.Main");
        info.setVmVersion("17.0.2+8");
        info.setParserName("JITWatch");
        info.setParserVersion("1.7.0");
        info.setLogFormat("HotSpot LogCompilation");
        info.setBaseTimestamp(1728211200000L);
        info.setParseCompleted(true);
        info.setModelClassesCount(2);
        info.getWarnings().add(
            "No class locations were configured. JDK classes may still resolve, "
                + "but application classes may be missing unless available to the analyzer through another classpath."
        );
        info.getParseErrors().add("tag error: unrecognized <task> attribute");
        info.getParseErrors().add("truncation: unexpected end of file");
        info.getWarnings().add("No compiler thread set");
        info.getParserMessages().add("Adding configured classpath: file:/app/target/classes/");
        info.setHeaderLines(3);
        info.setClassLoaderLines(5);
        info.setCompilationLines(7);
        info.setAssemblyLines(11);
        return info;
    }

    private static byte[] serializedBytes(AnalysisReport report) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        new JsonReportSerializer().write(report, out);
        return out.toByteArray();
    }

    private AnalysisReport roundTrip(AnalysisReport report) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        serializer.write(report, out);
        return serializer.read(new ByteArrayInputStream(out.toByteArray()));
    }

    private static final class TrackingOutputStream extends ByteArrayOutputStream {

        private boolean closed;

        @Override
        public void close() throws IOException {
            closed = true;
            super.close();
        }
    }

    private static final class TrackingInputStream extends ByteArrayInputStream {

        private boolean closed;

        private TrackingInputStream(byte[] bytes) {
            super(bytes);
        }

        @Override
        public void close() throws IOException {
            closed = true;
            super.close();
        }
    }

    @Nested
    @DisplayName("complete report")
    class CompleteReport {

        @Test
        void test_every_field_survives_serialization() throws IOException {
            AnalysisReport original = AnalysisReport.builder()
                .parserInfo(completeParserInfo())
                .codeCacheEvents(List.of(
                    new CodeCacheEventInfo(CodeCacheEventInfo.Type.COMPILATION, 12.5, 4096L)
                ))
                .build();

            byte[] bytes = serializedBytes(original);

            assertThat(bytes).isNotEmpty();
            assertThat(new String(bytes, StandardCharsets.UTF_8)).startsWith("{");

            assertThat(roundTrip(original)).isEqualTo(original);
        }

        @Test
        void test_parser_environment_scalars_are_exact() throws IOException {
            AnalysisReport restored = roundTrip(AnalysisReport.builder().parserInfo(completeParserInfo()).build());

            assertThat(restored.getParserInfo().getParserName()).isEqualTo("JITWatch");
            assertThat(restored.getParserInfo().getParserVersion()).isEqualTo("1.7.0");
            assertThat(restored.getParserInfo().getLogFormat()).isEqualTo("HotSpot LogCompilation");
            assertThat(restored.getParserInfo().isParseCompleted()).isTrue();
            assertThat(restored.getParserInfo().getVmVersion()).isEqualTo("17.0.2+8");
        }

        @Test
        void test_timestamp_and_version_scalars_are_exact() throws IOException {
            AnalysisReport restored = roundTrip(AnalysisReport.builder().parserInfo(completeParserInfo()).build());

            assertThat(restored.getParserInfo().getVmVersion()).isEqualTo("17.0.2+8");
            assertThat(restored.getParserInfo().getBaseTimestamp()).isEqualTo(1728211200000L);
            assertThat(restored.getParserInfo().getHeaderLines()).isEqualTo(3);
            assertThat(restored.getParserInfo().getClassLoaderLines()).isEqualTo(5);
            assertThat(restored.getParserInfo().getCompilationLines()).isEqualTo(7);
            assertThat(restored.getParserInfo().getAssemblyLines()).isEqualTo(11);
        }
    }

    @Nested
    @DisplayName("empty report")
    class EmptyReport {

        @Test
        void test_default_parser_info_round_trips() throws IOException {
            AnalysisReport original = AnalysisReport.builder().parserInfo(new ParserInfo()).build();

            AnalysisReport restored = roundTrip(original);

            assertThat(restored).isEqualTo(original);
        }

        @Test
        void test_empty_collections_stay_empty() throws IOException {
            ParserInfo info = roundTrip(AnalysisReport.builder().parserInfo(new ParserInfo()).build()).getParserInfo();

            assertThat(info.getModelClassesCount()).isZero();
            assertThat(info.getParseErrors()).isEmpty();
            assertThat(info.getLoggedClassLocationsCount()).isEqualTo(0);
            assertThat(info.getWarnings()).isEmpty();
            assertThat(info.getWarnings()).isEmpty();
            assertThat(info.getParserMessages()).isEmpty();
        }
    }

    @Nested
    @DisplayName("nullable values")
    class NullableValues {

        @Test
        void test_null_strings_come_back_null() throws IOException {
            ParserInfo info = new ParserInfo();
            info.setLogFile(null);
            info.setMainClass(null);
            info.setVmVersion(null);

            ParserInfo restored = roundTrip(AnalysisReport.builder().parserInfo(info).build()).getParserInfo();

            assertThat(restored.getLogFile()).isNull();
            assertThat(restored.getMainClass()).isNull();
            assertThat(restored.getVmVersion()).isNull();
        }

        @Test
        void test_empty_strings_stay_empty() throws IOException {
            ParserInfo info = new ParserInfo();
            info.setLogFile("");
            info.setMainClass("");
            info.setVmVersion("");

            ParserInfo restored = roundTrip(AnalysisReport.builder().parserInfo(info).build()).getParserInfo();

            assertThat(restored.getLogFile()).isEmpty();
            assertThat(restored.getMainClass()).isEmpty();
            assertThat(restored.getVmVersion()).isEmpty();
        }

        @Test
        void test_null_parser_info_stays_null() throws IOException {
            AnalysisReport restored = roundTrip(AnalysisReport.builder().parserInfo(null).build());

            assertThat(restored.getParserInfo()).isNull();
        }
    }

    @Nested
    @DisplayName("JSON input")
    class JsonInput {

        @Test
        void test_malformed_json_is_rejected() {
            assertThatThrownBy(() -> serializer.read(new ByteArrayInputStream("{ invalid json".getBytes(StandardCharsets.UTF_8))))
                .isInstanceOf(IOException.class);
        }

        @Test
        void test_empty_input_is_rejected() {
            assertThatThrownBy(() -> serializer.read(new ByteArrayInputStream(new byte[0]))).isInstanceOf(IOException.class);
        }

        @Test
        void test_nested_collections_and_strings_round_trip() throws IOException {
            ParserInfo info = new ParserInfo();
            info.setModelClassesCount(2);
            info.getParseErrors().add("path: C:\\Program Files\\app");

            ParserInfo restored = roundTrip(AnalysisReport.builder().parserInfo(info).build()).getParserInfo();

            assertThat(restored.getModelClassesCount()).isEqualTo(2);
            assertThat(restored.getParseErrors()).containsExactly("path: C:\\Program Files\\app");
        }

        @Test
        void test_unknown_json_properties_are_ignored() throws IOException {
            String json = """
                {
                  "parserInfo": {},
                  "futureField": {
                    "someValue": 123
                  }
                }
                """;

            AnalysisReport restored = serializer.read(new ByteArrayInputStream(json.getBytes(StandardCharsets.UTF_8)));

            assertThat(restored).isNotNull();
            assertThat(restored.getParserInfo()).isNotNull();
        }
    }

    @Nested
    @DisplayName("compilation timeline")
    class CompilationTimeline {

        @Test
        void test_timeline_events_survive_the_round_trip() throws IOException {
            CompilationTimelineEvent event = CompilationTimelineEvent.builder()
                .type(CompilationTimelineEvent.Type.NMETHOD)
                .timestampMillis(1.25)
                .method(CompilationTimelineEvent.MethodRef.builder()
                    .methodId(METHOD_ID)
                    .methodName("work")
                    .signature("example.Sample")
                    .returnTypeName("int")
                    .paramTypeNames(new String[]{"int", "long"})
                    .build())
                .compiler(Compiler.C1)
                .compilationKind(CompilationKind.OSR)
                .level(Level.LEVEL_3)
                .build();

            AnalysisReport original = AnalysisReport.builder()
                .compilationTimeline(List.of(event))
                .build();

            AnalysisReport restored = roundTrip(original);

            assertThat(restored.getCompilationTimeline()).hasSize(1);
            CompilationTimelineEvent restoredEvent = restored.getCompilationTimeline().get(0);
            assertThat(restoredEvent.getType()).isEqualTo(CompilationTimelineEvent.Type.NMETHOD);
            assertThat(restoredEvent.getTimestampMillis()).isEqualTo(1.25);
            assertThat(restoredEvent.getMethod()).isNotNull();
            assertThat(restoredEvent.getMethod().getMethodId()).isEqualTo(METHOD_ID);
            assertThat(restoredEvent.getMethod().getMethodName()).isEqualTo("work");
            assertThat(restoredEvent.getMethod().getSignature()).isEqualTo("example.Sample");
            assertThat(restoredEvent.getMethod().getReturnTypeName()).isEqualTo("int");
            assertThat(restoredEvent.getMethod().getParamTypeNames()).containsExactly("int", "long");
            assertThat(restoredEvent.getCompiler()).isEqualTo(Compiler.C1);
            assertThat(restoredEvent.getCompilationKind()).isEqualTo(CompilationKind.OSR);
            assertThat(restoredEvent.getLevel()).isEqualTo(Level.LEVEL_3);
        }

        @Test
        void test_a_report_without_a_timeline_reads_as_an_empty_timeline() throws IOException {
            String legacyJson = """
                {
                  "parserInfo": {
                    "logFile": "legacy.log"
                  }
                }
                """;

            AnalysisReport restored = serializer.read(
                new ByteArrayInputStream(legacyJson.getBytes(StandardCharsets.UTF_8))
            );

            assertThat(restored).isNotNull();
            assertThat(restored.getCompilationTimeline()).isNotNull().isEmpty();
        }
    }

    private static final class CountingInputStream extends ByteArrayInputStream {

        private long bytesRead;

        private CountingInputStream(byte[] bytes) {
            super(bytes);
        }

        @Override
        public int read() {
            int b = super.read();
            if (b != -1) bytesRead++;
            return b;
        }

        @Override
        public int read(byte[] b, int off, int len) {
            int n = super.read(b, off, len);
            if (n != -1) bytesRead += n;
            return n;
        }
    }

    @Nested
    @DisplayName("size limit")
    class SizeLimit {

        @Test
        void test_normal_report_round_trips_under_the_limit() throws IOException {
            AnalysisReport original = AnalysisReport.builder().parserInfo(completeParserInfo()).build();

            long limit = serializedBytes(original).length + 64L;
            JsonReportSerializer limitedSerializer = new JsonReportSerializer(limit);

            ByteArrayOutputStream out = new ByteArrayOutputStream();
            limitedSerializer.write(original, out);

            assertThat(limitedSerializer.read(new ByteArrayInputStream(out.toByteArray()))).isEqualTo(original);
        }

        @Test
        void test_report_at_the_size_limit_is_accepted_and_readable() throws IOException {
            AnalysisReport original = AnalysisReport.builder().parserInfo(completeParserInfo()).build();

            int exactSize = serializedBytes(original).length;
            JsonReportSerializer atLimit = new JsonReportSerializer(exactSize);

            ByteArrayOutputStream out = new ByteArrayOutputStream();
            atLimit.write(original, out);

            assertThat(out.size()).isEqualTo(exactSize);
            assertThat(atLimit.read(new ByteArrayInputStream(out.toByteArray()))).isEqualTo(original);
        }

        @Test
        void test_serialization_rejects_a_report_over_the_limit() throws IOException {
            AnalysisReport report = AnalysisReport.builder().parserInfo(completeParserInfo()).build();

            long tooSmall = serializedBytes(report).length - 1L;

            assertThatThrownBy(() -> new JsonReportSerializer(tooSmall).write(report, new ByteArrayOutputStream()))
                .isInstanceOf(IOException.class)
                .hasMessageContaining("exceeds maximum size");
        }

        @Test
        void test_deserialization_rejects_oversized_input() throws IOException {
            byte[] bytes = serializedBytes(AnalysisReport.builder().parserInfo(completeParserInfo()).build());

            JsonReportSerializer smallLimit = new JsonReportSerializer(bytes.length / 2L);

            assertThatThrownBy(() -> smallLimit.read(new ByteArrayInputStream(bytes)))
                .isInstanceOf(IOException.class)
                .hasMessageContaining("exceeds maximum size");
        }

        @Test
        void test_deserialization_does_not_buffer_full_oversized_payload() throws IOException {
            byte[] bytes = serializedBytes(AnalysisReport.builder().parserInfo(completeParserInfo()).build());
            long limit = bytes.length / 2L;

            CountingInputStream countingIn = new CountingInputStream(bytes);
            JsonReportSerializer smallLimit = new JsonReportSerializer(limit);

            assertThatThrownBy(() -> smallLimit.read(countingIn))
                .isInstanceOf(IOException.class)
                .hasMessageContaining("exceeds maximum size");

            assertThat(countingIn.bytesRead).isLessThan(bytes.length);
        }
    }

    @Nested
    @DisplayName("stream lifecycle")
    class StreamLifecycle {

        @Test
        void test_write_does_not_close_caller_output_stream() throws IOException {
            TrackingOutputStream out = new TrackingOutputStream();
            serializer.write(AnalysisReport.builder().parserInfo(completeParserInfo()).build(), out);

            assertThat(out.closed).isFalse();
            assertThat(out.size()).isPositive();
        }

        @Test
        void test_read_does_not_close_caller_input_stream() throws IOException {
            byte[] bytes = serializedBytes(AnalysisReport.builder().parserInfo(completeParserInfo()).build());

            TrackingInputStream in = new TrackingInputStream(bytes);
            serializer.read(in);

            assertThat(in.closed).isFalse();
        }
    }
}

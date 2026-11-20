package com.observe.session.serialization;

import com.observe.domain.analysis.model.AnalysisReport;
import com.observe.domain.analysis.model.ParserInfo;
import com.observe.domain.analysis.model.methods.*;
import com.observe.domain.analysis.model.methods.Compiler;
import com.observe.domain.session.dto.MethodDto;
import com.observe.domain.session.serialization.JsonReportSerializer;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("JavaReportSerializer round-trip")
class JsonReportSerializerTest {

    private final JsonReportSerializer serializer = new JsonReportSerializer();

    private static ParserInfo completeParserInfo() {
        ParserInfo info = new ParserInfo();
        info.setLogFile("hotspot.log");
        info.setMainClass("com.example.Main");
        info.setVmVersion("17.0.2+8");
        info.setParserName("JITWatch");
        info.setParserVersion("1.7.0");
        info.setLogFormat("HotSpot LogCompilation");
        info.setJdkMajorVersion(17);
        info.setBaseTimestamp(1728211200000L);
        info.setParseCompleted(true);
        info.getModelClasses().add("com.example.Foo");
        info.getModelClasses().add("com.example.Bar");
        info.setHasParseError(true);
        info.setHiddenClassWarningNeeded(true);
        info.setHiddenClassWarning("hidden classes were filtered out");
        info.getLoggedClassLocations().add("/app/app.jar");
        info.getLoggedClassLocations().add("/app/lib/dep.jar");
        info.getConfiguredClassLocations().add("target/classes");
        info.getConfiguredSourceLocations().add("jdk/lib/src.zip");
        info.getConfigurationWarnings().add(
            "No class locations were configured. JDK classes may still resolve, "
                + "but application classes may be missing unless available to the analyzer through another classpath."
        );
        info.getParseErrors().add("tag error: unrecognized <task> attribute");
        info.getParseErrors().add("truncation: unexpected end of file");
        info.getParserWarnings().add("No compiler thread set");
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
            AnalysisReport original = AnalysisReport.builder().parserInfo(completeParserInfo()).build();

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

            assertThat(restored.getParserInfo().getJdkMajorVersion()).isEqualTo(17);
            assertThat(restored.getParserInfo().getBaseTimestamp()).isEqualTo(1728211200000L);
            assertThat(restored.getParserInfo().getHeaderLines()).isEqualTo(3);
            assertThat(restored.getParserInfo().getClassLoaderLines()).isEqualTo(5);
            assertThat(restored.getParserInfo().getCompilationLines()).isEqualTo(7);
            assertThat(restored.getParserInfo().getAssemblyLines()).isEqualTo(11);
        }

        @Test
        void test_parser_errors_and_log_messages_are_preserved() throws IOException {
            AnalysisReport restored = roundTrip(AnalysisReport.builder().parserInfo(completeParserInfo()).build());

            ParserInfo info = restored.getParserInfo();

            assertThat(info.getParseErrors()).containsExactly(
                "tag error: unrecognized <task> attribute",
                "truncation: unexpected end of file"
            );

            assertThat(info.getParserWarnings()).containsExactly("No compiler thread set");
            assertThat(info.getParserMessages()).containsExactly("Adding configured classpath: file:/app/target/classes/");
            assertThat(info.getLoggedClassLocations()).containsExactly("/app/app.jar", "/app/lib/dep.jar");
            assertThat(info.getConfiguredClassLocations()).containsExactly("target/classes");
            assertThat(info.getConfiguredSourceLocations()).containsExactly("jdk/lib/src.zip");
            assertThat(info.getConfigurationWarnings()).containsExactly(
                "No class locations were configured. JDK classes may still resolve, "
                    + "but application classes may be missing unless available to the analyzer through another classpath."
            );

            assertThat(info.isHasParseError()).isTrue();
            assertThat(info.getTotalClassifiedLines()).isEqualTo(3 + 5 + 7 + 11);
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

            assertThat(info.getModelClasses()).isEmpty();
            assertThat(info.getParseErrors()).isEmpty();
            assertThat(info.getLoggedClassLocations()).isEmpty();
            assertThat(info.getConfiguredClassLocations()).isEmpty();
            assertThat(info.getConfiguredSourceLocations()).isEmpty();
            assertThat(info.getConfigurationWarnings()).isEmpty();
            assertThat(info.getParserWarnings()).isEmpty();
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
            info.setHiddenClassWarning(null);

            ParserInfo restored = roundTrip(AnalysisReport.builder().parserInfo(info).build()).getParserInfo();

            assertThat(restored.getLogFile()).isNull();
            assertThat(restored.getMainClass()).isNull();
            assertThat(restored.getVmVersion()).isNull();
            assertThat(restored.getHiddenClassWarning()).isNull();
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
            info.getModelClasses().addAll(List.of("com.example.Outer", "com.example.Outer$Inner"));
            info.getParseErrors().add("path: C:\\Program Files\\app");

            ParserInfo restored = roundTrip(AnalysisReport.builder().parserInfo(info).build()).getParserInfo();

            assertThat(restored.getModelClasses()).containsExactly("com.example.Outer", "com.example.Outer$Inner");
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
    @DisplayName("compiled methods")
    class CompiledMethods {

        @Test
        void test_compiler_counts_survive_the_round_trip() throws IOException {
            CompiledMethodsInfo compiledMethodsInfo = new CompiledMethodsInfo();
            CompiledMethodInfo method = CompiledMethodInfo.builder()
                .memberSignature("com.observe.probe.Events.compiled")
                .classSignature("com.observe.probe.Events")
                .memberName("compiled")
                .returnTypeName("int")
                .paramTypeNames(new String[]{"int"})
                .compiled(true)
                .emittedCount(1)
                .build();
            method.addCompilation(CompilationEntry.builder()
                .compileId("1")
                .compiler(Compiler.C2)
                .compilationKind(CompilationKind.UNKNOWN)
                .emitted(true)
                .level(4)
                .nativeSize(256)
                .iicount(10000L)
                .build());
            compiledMethodsInfo.addMethod(method);

            AnalysisReport original = AnalysisReport.builder().compiledMethodsInfo(compiledMethodsInfo).build();

            AnalysisReport restored = roundTrip(original);

            assertThat(restored.getCompiledMethodsInfo().getMethods()).hasSize(1);
            assertThat(restored.getCompiledMethodsInfo().getMethods().get(0).getCompilerCounts()).hasSize(1);
            MethodDto.CompilerCompilationCount compilerCount = restored.getCompiledMethodsInfo().getMethods().get(0).getCompilerCounts().get(0);
            assertThat(compilerCount.compiler()).isEqualTo(Compiler.C2);
            assertThat(compilerCount.compilationKind()).isEqualTo(CompilationKind.UNKNOWN);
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

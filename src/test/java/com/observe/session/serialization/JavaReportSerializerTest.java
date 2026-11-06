package com.observe.session.serialization;

import com.observe.analysis.model.AnalysisReport;
import com.observe.analysis.model.HeaderLine;
import com.observe.analysis.model.ParserInfo;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.io.*;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("JavaReportSerializer round-trip")
class JavaReportSerializerTest {

    private final JavaReportSerializer serializer = new JavaReportSerializer();

    private static ParserInfo completeParserInfo() {
        ParserInfo info = new ParserInfo();
        info.setLogFile("hotspot.log");
        info.setVmCommand("java -XX:+LogCompilation -cp app.jar Main");
        info.setJdkMajorVersion(17);
        info.setBaseTimestamp(1728211200L);
        info.getLocatedClasses().add("com.example.Foo");
        info.getLocatedClasses().add("com.example.Bar");
        info.getModelParseErrors().add("model problem");
        info.setHasParseError(true);
        info.setHiddenClassWarningNeeded(true);
        info.setHiddenClassWarning("hidden classes were filtered out");
        info.getClassLocations().add("/app/app.jar");
        info.getClassLocations().add("/app/lib/dep.jar");
        info.getParseErrors().add("tag error: unrecognized <task> attribute");
        info.getParseErrors().add("truncation: unexpected end of file");
        info.getLogMessages().add("No compiler thread set");
        info.setHeaderLines(3);
        info.setClassLoaderLines(5);
        info.setCompilationLines(7);
        info.setAssemblyLines(11);
        info.getHeader().add(new HeaderLine(0L, "Java HotSpot(TM) 64-Bit Server VM"));
        info.getHeader().add(new HeaderLine(1L, "version 17+35"));
        info.getHeader().add(new HeaderLine(2L, ""));
        return info;
    }

    private AnalysisReport roundTrip(AnalysisReport report) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        serializer.write(report, out);
        return serializer.read(new ByteArrayInputStream(out.toByteArray()));
    }

    private static byte[] serializedBytes(AnalysisReport report) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        new JavaReportSerializer().write(report, out);
        return out.toByteArray();
    }

    @Nested
    @DisplayName("complete report")
    class CompleteReport {

        @Test
        void test_every_field_survives_serialization() throws IOException {
            AnalysisReport original = new AnalysisReport(completeParserInfo());

            byte[] bytes = serializedBytes(original);
            assertThat(bytes).startsWith((byte) 0xAC, (byte) 0xED);
            assertThat(roundTrip(original)).isEqualTo(original);
        }

        @Test
        void test_nested_header_lines_keep_order_and_numbers() throws IOException {
            AnalysisReport restored = roundTrip(new AnalysisReport(completeParserInfo()));

            assertThat(restored.parserInfo().getHeader())
                .containsExactly(
                    new HeaderLine(0L, "Java HotSpot(TM) 64-Bit Server VM"),
                    new HeaderLine(1L, "version 17+35"),
                    new HeaderLine(2L, ""));
        }

        @Test
        void test_timestamp_and_version_scalars_are_exact() throws IOException {
            AnalysisReport restored = roundTrip(new AnalysisReport(completeParserInfo()));

            assertThat(restored.parserInfo().getJdkMajorVersion()).isEqualTo(17);
            assertThat(restored.parserInfo().getBaseTimestamp()).isEqualTo(1728211200L);
            assertThat(restored.parserInfo().getHeaderLines()).isEqualTo(3);
            assertThat(restored.parserInfo().getClassLoaderLines()).isEqualTo(5);
            assertThat(restored.parserInfo().getCompilationLines()).isEqualTo(7);
            assertThat(restored.parserInfo().getAssemblyLines()).isEqualTo(11);
        }

        @Test
        void test_parser_errors_and_log_messages_are_preserved() throws IOException {
            AnalysisReport restored = roundTrip(new AnalysisReport(completeParserInfo()));

            assertThat(restored.parserInfo().getParseErrors()).containsExactly(
                "tag error: unrecognized <task> attribute",
                "truncation: unexpected end of file");
            assertThat(restored.parserInfo().getLogMessages()).containsExactly("No compiler thread set");
            assertThat(restored.parserInfo().isHasParseError()).isTrue();
        }
    }

    @Nested
    @DisplayName("empty report")
    class EmptyReport {

        @Test
        void test_default_parser_info_round_trips() throws IOException {
            assertThat(roundTrip(new AnalysisReport(new ParserInfo())))
                .isEqualTo(new AnalysisReport(new ParserInfo()));
        }

        @Test
        void test_empty_collections_stay_empty() throws IOException {
            ParserInfo info = roundTrip(new AnalysisReport(new ParserInfo())).parserInfo();

            assertThat(info.getLocatedClasses()).isEmpty();
            assertThat(info.getParseErrors()).isEmpty();
            assertThat(info.getClassLocations()).isEmpty();
            assertThat(info.getLogMessages()).isEmpty();
            assertThat(info.getHeader()).isEmpty();
        }
    }

    @Nested
    @DisplayName("nullable values")
    class NullableValues {

        @Test
        void test_null_strings_come_back_null() throws IOException {
            ParserInfo info = new ParserInfo();
            info.setLogFile(null);
            info.setVmCommand(null);
            info.setHiddenClassWarning(null);

            ParserInfo restored = roundTrip(new AnalysisReport(info)).parserInfo();

            assertThat(restored.getLogFile()).isNull();
            assertThat(restored.getVmCommand()).isNull();
            assertThat(restored.getHiddenClassWarning()).isNull();
        }

        @Test
        void test_empty_strings_stay_empty() throws IOException {
            ParserInfo info = new ParserInfo();
            info.setLogFile("");
            info.setVmCommand("");

            ParserInfo restored = roundTrip(new AnalysisReport(info)).parserInfo();

            assertThat(restored.getLogFile()).isEmpty();
            assertThat(restored.getVmCommand()).isEmpty();
        }

        @Test
        void test_null_header_line_text_stays_null() throws IOException {
            ParserInfo info = new ParserInfo();
            info.getHeader().add(new HeaderLine(0L, null));

            ParserInfo restored = roundTrip(new AnalysisReport(info)).parserInfo();

            assertThat(restored.getHeader()).containsExactly(new HeaderLine(0L, null));
        }

        @Test
        void test_null_parser_info_piece_stays_null() throws IOException {
            assertThat(roundTrip(new AnalysisReport(null)).parserInfo()).isNull();
        }
    }

    @Nested
    @DisplayName("input filter")
    class InputFilter {

        @Test
        void test_unexpected_application_class_is_rejected() throws IOException {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            try (ObjectOutputStream objectOut = new ObjectOutputStream(out)) {
                objectOut.writeObject(new Unexpected());
            }

            assertThatThrownBy(() -> serializer.read(new ByteArrayInputStream(out.toByteArray())))
                .isInstanceOf(IOException.class);
        }

        @Test
        void test_stream_over_the_configured_maxbytes_is_rejected() throws IOException {
            byte[] bytes = serializedBytes(new AnalysisReport(completeParserInfo()));
            ObjectInputFilter smallLimit = JavaReportSerializer.createFilter(8);
            ObjectInputStream in = new ObjectInputStream(new ByteArrayInputStream(bytes));
            in.setObjectInputFilter(smallLimit);

            assertThatThrownBy(in::readObject).isInstanceOf(IOException.class);
        }

        @Test
        void test_malformed_input_is_rejected() {
            assertThatThrownBy(() -> serializer.read(new ByteArrayInputStream(new byte[]{1, 2, 3})))
                .isInstanceOf(IOException.class);
        }

        @Test
        void test_empty_input_is_rejected() {
            assertThatThrownBy(() -> serializer.read(new ByteArrayInputStream(new byte[0])))
                .isInstanceOf(IOException.class);
        }

        @Test
        void test_nested_collections_and_model_objects_round_trip() throws IOException {
            ParserInfo info = new ParserInfo();
            info.getLocatedClasses().addAll(List.of("com.example.Outer", "com.example.Outer$Inner"));
            info.getHeader().add(new HeaderLine(0L, "path: C:\\Program Files\\app"));

            AnalysisReport restored = roundTrip(new AnalysisReport(info));

            assertThat(restored.parserInfo().getLocatedClasses())
                .containsExactly("com.example.Outer", "com.example.Outer$Inner");
            assertThat(restored.parserInfo().getHeader())
                .containsExactly(new HeaderLine(0L, "path: C:\\Program Files\\app"));
        }
    }

    private static final class Unexpected implements Serializable {

        @Serial
        private static final long serialVersionUID = 1L;
    }
}

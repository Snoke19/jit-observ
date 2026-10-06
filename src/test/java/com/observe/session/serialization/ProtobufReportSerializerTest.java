package com.observe.session.serialization;

import com.observe.analysis.model.HeaderLine;
import com.observe.analysis.model.ParserInfo;
import com.observe.analysis.report.ReportMapper;
import com.observe.analysis.report.ReportRunner;
import com.observe.analysis.report.proto.ReportProto;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("ProtobufReportSerializer round-trip")
class ProtobufReportSerializerTest {

    private final ProtobufReportSerializer serializer = new ProtobufReportSerializer();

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
        info.setAssemblyAvailable(true);
        info.setDisassemblerFilename("hsdis-amd64.so");
        info.setDisassemblerLibraryPath("/usr/lib/hsdis");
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

    private ReportRunner roundTrip(ReportRunner report) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        serializer.write(report, out);
        return serializer.read(new ByteArrayInputStream(out.toByteArray()));
    }

    private static byte[] serializedBytes(ReportRunner report) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        new ProtobufReportSerializer().write(report, out);
        return out.toByteArray();
    }

    @Nested
    @DisplayName("complete report")
    class CompleteReport {

        @Test
        void test_every_field_survives_serialization() throws IOException {
            ReportRunner original = new ReportRunner(completeParserInfo());

            assertThat(serializedBytes(original)).isNotEmpty();
            ReportRunner restored = roundTrip(original);

            assertThat(restored).isEqualTo(original);
        }

        @Test
        void test_nested_header_lines_keep_order_and_numbers() throws IOException {
            ReportRunner restored = roundTrip(new ReportRunner(completeParserInfo()));

            assertThat(restored.parserInfo().getHeader())
                .containsExactly(
                    new HeaderLine(0L, "Java HotSpot(TM) 64-Bit Server VM"),
                    new HeaderLine(1L, "version 17+35"),
                    new HeaderLine(2L, ""));
        }

        @Test
        void test_timestamp_and_version_scalars_are_exact() throws IOException {
            ReportRunner restored = roundTrip(new ReportRunner(completeParserInfo()));

            assertThat(restored.parserInfo().getJdkMajorVersion()).isEqualTo(17);
            assertThat(restored.parserInfo().getBaseTimestamp()).isEqualTo(1728211200L);
            assertThat(restored.parserInfo().getHeaderLines()).isEqualTo(3);
            assertThat(restored.parserInfo().getClassLoaderLines()).isEqualTo(5);
            assertThat(restored.parserInfo().getCompilationLines()).isEqualTo(7);
            assertThat(restored.parserInfo().getAssemblyLines()).isEqualTo(11);
        }

        @Test
        void test_parser_errors_and_log_messages_are_preserved() throws IOException {
            ReportRunner restored = roundTrip(new ReportRunner(completeParserInfo()));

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
            ReportRunner restored = roundTrip(new ReportRunner(new ParserInfo()));

            assertThat(restored).isEqualTo(new ReportRunner(new ParserInfo()));
        }

        @Test
        void test_empty_collections_stay_empty() throws IOException {
            ReportRunner restored = roundTrip(new ReportRunner(new ParserInfo()));

            ParserInfo info = restored.parserInfo();
            assertThat(info.getLocatedClasses()).isEmpty();
            assertThat(info.getModelParseErrors()).isEmpty();
            assertThat(info.getClassLocations()).isEmpty();
            assertThat(info.getParseErrors()).isEmpty();
            assertThat(info.getLogMessages()).isEmpty();
            assertThat(info.getHeader()).isEmpty();
        }

        @Test
        void test_zero_scalars_and_false_flags_survive() throws IOException {
            ReportRunner restored = roundTrip(new ReportRunner(new ParserInfo()));

            ParserInfo info = restored.parserInfo();
            assertThat(info.getJdkMajorVersion()).isZero();
            assertThat(info.getBaseTimestamp()).isZero();
            assertThat(info.isHasParseError()).isFalse();
            assertThat(info.isHiddenClassWarningNeeded()).isFalse();
            assertThat(info.isAssemblyAvailable()).isFalse();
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
            info.setDisassemblerFilename(null);
            info.setDisassemblerLibraryPath(null);

            ParserInfo restored = roundTrip(new ReportRunner(info)).parserInfo();

            assertThat(restored.getLogFile()).isNull();
            assertThat(restored.getVmCommand()).isNull();
            assertThat(restored.getHiddenClassWarning()).isNull();
            assertThat(restored.getDisassemblerFilename()).isNull();
            assertThat(restored.getDisassemblerLibraryPath()).isNull();
        }

        @Test
        void test_plain_strings_collapse_empty_to_null() throws IOException {
            ParserInfo info = new ParserInfo();
            info.setLogFile("");
            info.setVmCommand("");

            ParserInfo restored = roundTrip(new ReportRunner(info)).parserInfo();

            assertThat(restored.getLogFile()).isNull();
            assertThat(restored.getVmCommand()).isNull();
        }

        @Test
        void test_optional_strings_keep_empty_distinct_from_null() throws IOException {
            ParserInfo info = new ParserInfo();
            info.setHiddenClassWarning("");
            info.setDisassemblerFilename("");
            info.setDisassemblerLibraryPath("");

            ParserInfo restored = roundTrip(new ReportRunner(info)).parserInfo();

            assertThat(restored.getHiddenClassWarning()).isEqualTo("");
            assertThat(restored.getDisassemblerFilename()).isEqualTo("");
            assertThat(restored.getDisassemblerLibraryPath()).isEqualTo("");
        }

        @Test
        void test_null_header_line_text_comes_back_empty() throws IOException {
            ParserInfo info = new ParserInfo();
            info.getHeader().add(new HeaderLine(0L, null));

            ParserInfo restored = roundTrip(new ReportRunner(info)).parserInfo();

            assertThat(restored.getHeader()).containsExactly(new HeaderLine(0L, ""));
        }

        @Test
        void test_null_parser_info_piece_comes_back_empty() throws IOException {
            ReportRunner restored = roundTrip(new ReportRunner(null));

            assertThat(restored.parserInfo()).isEqualTo(new ParserInfo());
        }
    }

    @Nested
    @DisplayName("format version compatibility")
    class FormatVersionCompatibility {

        private byte[] serialized(ReportProto.Report proto) throws IOException {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            proto.writeTo(out);
            return out.toByteArray();
        }

        @Test
        void test_written_files_carry_the_current_version() throws IOException {
            ReportProto.Report proto = ReportMapper.toProto(new ReportRunner(new ParserInfo()));

            assertThat(proto.getFormatVersion()).isEqualTo(ReportMapper.REPORT_FORMAT_VERSION);
            assertThat(roundTrip(new ReportRunner(new ParserInfo())))
                .isEqualTo(new ReportRunner(new ParserInfo()));
        }

        @Test
        void test_legacy_files_without_a_version_still_read() throws IOException {
            ReportProto.Report legacy = ReportMapper.toProto(new ReportRunner(completeParserInfo()))
                .toBuilder()
                .clearFormatVersion()
                .build();

            ReportRunner restored = serializer.read(new ByteArrayInputStream(serialized(legacy)));

            assertThat(restored).isEqualTo(new ReportRunner(completeParserInfo()));
        }

        @Test
        void test_newer_files_are_rejected() throws IOException {
            ReportProto.Report future = ReportMapper.toProto(new ReportRunner(completeParserInfo()))
                .toBuilder()
                .setFormatVersion(ReportMapper.REPORT_FORMAT_VERSION + 1)
                .build();
            byte[] bytes = serialized(future);

            assertThatThrownBy(() -> serializer.read(new ByteArrayInputStream(bytes)))
                .isInstanceOf(IOException.class)
                .hasMessageContaining("Unsupported report format version");
        }
    }
}

package com.observe.session.serialization;

import com.observe.domain.analysis.model.AnalysisReport;
import com.observe.domain.analysis.model.ParserInfo;
import com.observe.domain.session.serialization.JavaReportSerializer;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.io.*;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("JavaReportSerializer round-trip")
class JavaReportSerializerTest {

    private final JavaReportSerializer serializer = new JavaReportSerializer();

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
        info.getConfigurationWarnings().add("No class locations were configured. JDK classes may still resolve, "
            + "but application classes may be missing unless available to the analyzer through another classpath.");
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
            AnalysisReport original = AnalysisReport.builder().parserInfo(completeParserInfo()).build();

            byte[] bytes = serializedBytes(original);
            assertThat(bytes).startsWith((byte) 0xAC, (byte) 0xED);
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

            assertThat(restored.getParserInfo().getParseErrors()).containsExactly(
                "tag error: unrecognized <task> attribute",
                "truncation: unexpected end of file");
            assertThat(restored.getParserInfo().getParserWarnings()).containsExactly("No compiler thread set");
            assertThat(restored.getParserInfo().getParserMessages())
                .containsExactly("Adding configured classpath: file:/app/target/classes/");
            assertThat(restored.getParserInfo().getLoggedClassLocations())
                .containsExactly("/app/app.jar", "/app/lib/dep.jar");
            assertThat(restored.getParserInfo().getConfiguredClassLocations()).containsExactly("target/classes");
            assertThat(restored.getParserInfo().getConfiguredSourceLocations()).containsExactly("jdk/lib/src.zip");
            assertThat(restored.getParserInfo().getConfigurationWarnings())
                .containsExactly("No class locations were configured. JDK classes may still resolve, "
                    + "but application classes may be missing unless available to the analyzer through another classpath.");
            assertThat(restored.getParserInfo().isHasParseError()).isTrue();
            // The derived total is not serialized but always matches the counts.
            assertThat(restored.getParserInfo().getTotalClassifiedLines()).isEqualTo(3 + 5 + 7 + 11);
        }
    }

    @Nested
    @DisplayName("empty report")
    class EmptyReport {

        @Test
        void test_default_parser_info_round_trips() throws IOException {
            // An in-memory ParserInfo has null parser metadata until the
            // extractor fills it; readObject normalizes the required non-null
            // fields on the way back in. Normalization is stable: a second
            // round-trip of the restored report is byte-for-byte equal.
            AnalysisReport first = roundTrip(AnalysisReport.builder().parserInfo(new ParserInfo()).build());
            AnalysisReport second = roundTrip(first);

            assertThat(second).isEqualTo(first);
            assertThat(second.getParserInfo().getParserName()).isEqualTo("Unknown");
            assertThat(second.getParserInfo().getParserVersion()).isEqualTo("Unknown");
            assertThat(second.getParserInfo().getLogFormat()).isEqualTo("Unknown");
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
        void test_null_parser_info_piece_stays_null() throws IOException {
            assertThat(roundTrip(AnalysisReport.builder().parserInfo(null).build()).getParserInfo()).isNull();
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
        void test_boxed_scalars_used_by_the_report_model_are_allowed() throws IOException, ClassNotFoundException {
            // CompiledMethodInfo/CompilationEntry/LifecycleView store nullable
            // numbers and flags as boxed types; the allowlist must cover all of them.
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            try (ObjectOutputStream objectOut = new ObjectOutputStream(out)) {
                objectOut.writeObject(new ArrayList<>(List.of(1, 1L, 1.0, true)));
            }

            ObjectInputStream in = new ObjectInputStream(new ByteArrayInputStream(out.toByteArray()));
            in.setObjectInputFilter(JavaReportSerializer.createFilter(4096));

            assertThat(in.readObject()).isEqualTo(List.of(1, 1L, 1.0, true));
        }

        @Test
        void test_stream_over_the_configured_maxbytes_is_rejected() throws IOException {
            byte[] bytes = serializedBytes(AnalysisReport.builder().parserInfo(completeParserInfo()).build());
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
        void test_nested_collections_and_strings_round_trip() throws IOException {
            ParserInfo info = new ParserInfo();
            info.getModelClasses().addAll(List.of("com.example.Outer", "com.example.Outer$Inner"));
            info.getParseErrors().add("path: C:\\Program Files\\app");

            AnalysisReport restored = roundTrip(AnalysisReport.builder().parserInfo(info).build());

            assertThat(restored.getParserInfo().getModelClasses())
                .containsExactly("com.example.Outer", "com.example.Outer$Inner");
            assertThat(restored.getParserInfo().getParseErrors())
                .containsExactly("path: C:\\Program Files\\app");
        }
    }

    @Nested
    @DisplayName("size limit")
    class SizeLimit {

        @Test
        void test_normal_report_round_trips_under_the_limit() throws IOException {
            AnalysisReport original = AnalysisReport.builder().parserInfo(completeParserInfo()).build();
            long limit = serializedBytes(original).length + 64L;

            ByteArrayOutputStream out = new ByteArrayOutputStream();
            new JavaReportSerializer(limit).write(original, out);

            assertThat(new JavaReportSerializer(limit).read(new ByteArrayInputStream(out.toByteArray())))
                .isEqualTo(original);
        }

        @Test
        void test_report_at_the_size_limit_is_accepted_and_readable() throws IOException {
            AnalysisReport original = AnalysisReport.builder().parserInfo(completeParserInfo()).build();
            int exactSize = serializedBytes(original).length;
            JavaReportSerializer atLimit = new JavaReportSerializer(exactSize);

            ByteArrayOutputStream out = new ByteArrayOutputStream();
            atLimit.write(original, out);

            assertThat(out.size()).isEqualTo(exactSize);
            assertThat(atLimit.read(new ByteArrayInputStream(out.toByteArray()))).isEqualTo(original);
        }

        @Test
        void test_serialization_rejects_a_report_over_the_limit() throws IOException {
            AnalysisReport report = AnalysisReport.builder().parserInfo(completeParserInfo()).build();
            long tooSmall = serializedBytes(report).length - 1L;

            assertThatThrownBy(() -> new JavaReportSerializer(tooSmall).write(report, new ByteArrayOutputStream()))
                .isInstanceOf(IOException.class)
                .hasMessageContaining("exceeds maximum size");
        }

        @Test
        void test_deserialization_rejects_oversized_input() throws IOException {
            byte[] bytes = serializedBytes(AnalysisReport.builder().parserInfo(completeParserInfo()).build());
            JavaReportSerializer smallLimit = new JavaReportSerializer(bytes.length / 2L);

            assertThatThrownBy(() -> smallLimit.read(new ByteArrayInputStream(bytes)))
                .isInstanceOf(IOException.class);
        }
    }

    /**
     * The fixture was serialized by the pre-refactor ParserInfo, which still had
     * vmCommand, locatedClasses, modelParseErrors, the raw header list and the
     * old classLocations/logMessages field names (see
     * src/test/resources/legacy). serialVersionUID is unchanged, so those
     * streams must still be readable: the removed and renamed fields are
     * discarded and the fields this model version added come back at their
     * defaults.
     */
    @Nested
    @DisplayName("legacy report compatibility")
    class LegacyReports {

        @Test
        void test_report_from_the_previous_model_version_is_still_readable() throws IOException {
            try (InputStream in = getClass().getResourceAsStream("/legacy/v1-parser-info-report.ser")) {
                assertThat(in).as("legacy fixture on the test classpath").isNotNull();

                AnalysisReport restored = serializer.read(in);

                // Fields that existed in both versions are preserved.
                assertThat(restored.getParserInfo().getLogFile()).isEqualTo("hotspot.log");
                assertThat(restored.getParserInfo().getJdkMajorVersion()).isEqualTo(17);
                assertThat(restored.getParserInfo().getBaseTimestamp()).isEqualTo(1728211200000L);
                assertThat(restored.getParserInfo().isHasParseError()).isFalse();
                assertThat(restored.getParserInfo().isHiddenClassWarningNeeded()).isFalse();
                assertThat(restored.getParserInfo().getHiddenClassWarning()).isEmpty();
                assertThat(restored.getParserInfo().getParseErrors()).containsExactly("old: parse error");
                assertThat(restored.getParserInfo().getHeaderLines()).isEqualTo(2);
                assertThat(restored.getParserInfo().getClassLoaderLines()).isEqualTo(5);
                assertThat(restored.getParserInfo().getCompilationLines()).isEqualTo(7);
                assertThat(restored.getParserInfo().getAssemblyLines()).isEqualTo(11);

                // Removed fields are discarded; renamed ones do not carry over.
                assertThat(restored.getParserInfo().getMainClass()).isNull();
                assertThat(restored.getParserInfo().getModelClasses()).isEmpty();
                assertThat(restored.getParserInfo().getLoggedClassLocations()).isEmpty();
                assertThat(restored.getParserInfo().getParserWarnings()).isEmpty();
                assertThat(restored.getParserInfo().getParserMessages()).isEmpty();

                // Fields added by this model version come back at their defaults,
                // except the parser environment fields required non-null by the
                // API contract, which readObject normalizes to the fallback.
                assertThat(restored.getParserInfo().isParseCompleted()).isFalse();
                assertThat(restored.getParserInfo().getVmVersion()).isNull();
                assertThat(restored.getParserInfo().getParserName()).isEqualTo("Unknown");
                assertThat(restored.getParserInfo().getParserVersion()).isEqualTo("Unknown");
                assertThat(restored.getParserInfo().getLogFormat()).isEqualTo("Unknown");
                assertThat(restored.getParserInfo().getConfiguredClassLocations()).isEmpty();
                assertThat(restored.getParserInfo().getConfiguredSourceLocations()).isEmpty();
                assertThat(restored.getParserInfo().getConfigurationWarnings()).isEmpty();
            }
        }

        @Test
        void test_normalization_never_overwrites_present_values() throws IOException {
            // A current-version stream carries real parser metadata; readObject
            // must leave it untouched.
            AnalysisReport restored = roundTrip(AnalysisReport.builder().parserInfo(completeParserInfo()).build());

            assertThat(restored.getParserInfo().getParserName()).isEqualTo("JITWatch");
            assertThat(restored.getParserInfo().getParserVersion()).isEqualTo("1.7.0");
            assertThat(restored.getParserInfo().getLogFormat()).isEqualTo("HotSpot LogCompilation");
            assertThat(restored.getParserInfo().isParseCompleted()).isTrue();
        }
    }

    private static final class Unexpected implements Serializable {

        @Serial
        private static final long serialVersionUID = 1L;
    }
}

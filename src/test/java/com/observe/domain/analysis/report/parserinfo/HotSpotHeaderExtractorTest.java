package com.observe.domain.analysis.report.parserinfo;

import com.chrisnewland.jitwatch.model.NumberedLine;
import com.observe.domain.jitlog.extract.info.HotSpotHeaderExtractor;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicLong;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("HotSpotHeaderExtractor")
class HotSpotHeaderExtractorTest {

    static Stream<Arguments> classpathBasicForms() {
        return Stream.of(
            Arguments.of("Unix paths",
                header("<properties>", "java.class.path=/a.jar:/b.jar", "</properties>"),
                List.of("/a.jar", "/b.jar")),
            Arguments.of("Windows paths",
                header("<properties>", "java.class.path=C:\\a.jar;D:\\b.jar", "</properties>"),
                List.of("C:\\a.jar", "D:\\b.jar")),
            Arguments.of("Windows paths with spaces",
                header("<properties>", "java.class.path=C:\\My Projects\\app.jar;D:\\lib dir\\b.jar", "</properties>"),
                List.of("C:\\My Projects\\app.jar", "D:\\lib dir\\b.jar")),
            Arguments.of("single Windows drive path is not split at the drive colon",
                header("<properties>", "java.class.path=C:\\app\\application.jar", "</properties>"),
                List.of("C:\\app\\application.jar")),
            Arguments.of("forward-slash Windows drives in a colon list",
                header("<properties>", "java.class.path=/a:C:/b", "</properties>"),
                List.of("/a", "C:/b")),
            Arguments.of("multiple java.class.path lines",
                header("<properties>", "java.class.path=/a", "java.class.path=/b", "</properties>"),
                List.of("/a", "/b")),
            Arguments.of("line before <properties> is ignored",
                header("java.class.path=/a", "<properties>", "java.class.path=/b", "</properties>"),
                List.of("/b")),
            Arguments.of("line after </properties> is ignored",
                header("<properties>", "java.class.path=/a", "</properties>", "java.class.path=/b"),
                List.of("/a")),
            Arguments.of("tab-indented property line",
                header("<properties>", "\tjava.class.path=/a", "</properties>"),
                List.of("/a")),
            Arguments.of("equals sign inside path value",
                header("<properties>", "java.class.path=/opt/app=v1/x.jar", "</properties>"),
                List.of("/opt/app=v1/x.jar")),
            Arguments.of("CRLF line ending does not leak \\r into the entry",
                header("<properties>", "java.class.path=/a.jar\r", "</properties>"),
                List.of("/a.jar"))
        );
    }

    static Stream<Arguments> classpathEntrySemantics() {
        return Stream.of(
            Arguments.of("dedup + drop '.' + drop empty",
                header("<properties>", "java.class.path=/a::.:/b:/a", "</properties>"),
                List.of("/a", "/b")),
            Arguments.of("whitespace trimmed",
                header("<properties>", "  java.class.path=  /a : /b  ", "</properties>"),
                List.of("/a", "/b")),
            Arguments.of("empty classpath value",
                header("<properties>", "java.class.path=", "</properties>"),
                List.of()),
            Arguments.of("blank-only classpath value",
                header("<properties>", "java.class.path=   ", "</properties>"),
                List.of())
        );
    }

    static Stream<Arguments> classpathTagMatching() {
        return Stream.of(
            Arguments.of("<propertiesExtra> does not open block",
                header("<propertiesExtra>", "java.class.path=/a", "</propertiesExtra>"),
                List.of()),
            Arguments.of("</propertiesExtra> does not close block",
                header("<properties>", "</propertiesExtra>", "java.class.path=/a", "</properties>"),
                List.of("/a")),
            Arguments.of("<properties v='1'> opener accepted",
                header("<properties v='1'>", "java.class.path=/a", "</properties>"),
                List.of("/a")),
            Arguments.of("two properties blocks both scanned (concatenated logs)",
                header("<properties>", "java.class.path=/a", "</properties>",
                    "<properties>", "java.class.path=/b", "</properties>"),
                List.of("/a", "/b"))
        );
    }

    static Stream<Arguments> classpathEmptyOrAbsent() {
        return Stream.of(
            Arguments.of("null header", null, List.of()),
            Arguments.of("empty header", List.of(), List.of()),
            Arguments.of("no <properties> block",
                header("<hotspot_log>", "java.class.path=/a", "</hotspot_log>"),
                List.of()),
            Arguments.of("<properties> block without java.class.path",
                header("<properties>", "java.vm.version=17.0.21", "</properties>"),
                List.of())
        );
    }

    /**
     * Builds a header with monotonically increasing line numbers, like the JVM writes.
     */
    private static List<NumberedLine> header(String... lines) {
        AtomicLong id = new AtomicLong();
        return Arrays.stream(lines)
            .map(line -> new NumberedLine(id.getAndIncrement(), line))
            .toList();
    }

    @Nested
    @DisplayName("extractHeaderClasspath")
    class Classpath {

        @ParameterizedTest(name = "[{index}] {0}")
        @MethodSource("com.observe.domain.analysis.report.parserinfo.HotSpotHeaderExtractorTest#classpathBasicForms")
        @DisplayName("key/value lines — the only form real -Xlog headers use")
        void basicForms(String name, List<NumberedLine> header, List<String> expected) {
            assertThat(HotSpotHeaderExtractor.extractHeaderClasspath(header)).isEqualTo(expected);
        }

        @ParameterizedTest(name = "[{index}] {0}")
        @MethodSource("com.observe.domain.analysis.report.parserinfo.HotSpotHeaderExtractorTest#classpathEntrySemantics")
        @DisplayName("splitting, dedup and filtering of entries")
        void entrySemantics(String name, List<NumberedLine> header, List<String> expected) {
            assertThat(HotSpotHeaderExtractor.extractHeaderClasspath(header)).isEqualTo(expected);
        }

        @ParameterizedTest(name = "[{index}] {0}")
        @MethodSource("com.observe.domain.analysis.report.parserinfo.HotSpotHeaderExtractorTest#classpathTagMatching")
        @DisplayName("XML tag matching regressions")
        void tagMatching(String name, List<NumberedLine> header, List<String> expected) {
            assertThat(HotSpotHeaderExtractor.extractHeaderClasspath(header)).isEqualTo(expected);
        }

        @ParameterizedTest(name = "[{index}] {0}")
        @MethodSource("com.observe.domain.analysis.report.parserinfo.HotSpotHeaderExtractorTest#classpathEmptyOrAbsent")
        @DisplayName("empty or absent input")
        void emptyOrAbsent(String name, List<NumberedLine> header, List<String> expected) {
            assertThat(HotSpotHeaderExtractor.extractHeaderClasspath(header)).isEqualTo(expected);
        }

        @Test
        @DisplayName("null entries inside the list are skipped, not thrown on")
        void nullEntriesSkipped() {
            AtomicLong id = new AtomicLong();
            List<NumberedLine> input = new ArrayList<>();
            input.add(new NumberedLine(id.getAndIncrement(), "<properties>"));
            input.add(null);
            input.add(new NumberedLine(id.getAndIncrement(), "java.class.path=/a.jar"));
            input.add(new NumberedLine(id.getAndIncrement(), null));
            input.add(new NumberedLine(id.getAndIncrement(), "</properties>"));

            assertThat(HotSpotHeaderExtractor.extractHeaderClasspath(input)).containsExactly("/a.jar");
        }
    }

    @Nested
    @DisplayName("extractVmVersion")
    class VmVersion {

        @Test
        @DisplayName("null entries inside the list are skipped, not thrown on")
        void nullEntriesSkipped() {
            AtomicLong id = new AtomicLong();
            List<NumberedLine> input = new ArrayList<>();
            input.add(new NumberedLine(id.getAndIncrement(), "<vm_version>"));
            input.add(null);
            input.add(new NumberedLine(id.getAndIncrement(), "<release>21.0.1+12</release>"));
            input.add(new NumberedLine(id.getAndIncrement(), null));
            input.add(new NumberedLine(id.getAndIncrement(), "</vm_version>"));

            assertThat(HotSpotHeaderExtractor.extractVmVersion(input)).isEqualTo("21.0.1+12");
        }

        @Nested
        @DisplayName("when a vm_version/release value is present")
        class Present {

            @Test
            @DisplayName("multi-line form, as written by the JVM")
            void multiLine() {
                assertThat(HotSpotHeaderExtractor.extractVmVersion(header(
                    "<?xml version='1.0' encoding='UTF-8'?>",
                    "<hotspot_log version='160 1' time_ms='0'>",
                    "<vm_version>",
                    "<name>",
                    "OpenJDK 64-Bit Server VM",
                    "</name>",
                    "<release>",
                    "27.0.1.0.3+1-2",
                    "</release>",
                    "</vm_version>",
                    "<tty>"
                ))).isEqualTo("27.0.1.0.3+1-2");
            }

            @Test
            @DisplayName("single-line <release>value</release>")
            void singleLine() {
                assertThat(HotSpotHeaderExtractor.extractVmVersion(header(
                    "<vm_version>",
                    "<release>17.0.2+8</release>",
                    "</vm_version>"
                ))).isEqualTo("17.0.2+8");
            }

            @Test
            @DisplayName("whitespace around the value is trimmed")
            void whitespaceIsTrimmed() {
                assertThat(HotSpotHeaderExtractor.extractVmVersion(header(
                    "<vm_version>",
                    "  <release>   21.0.1+12   </release>  ",
                    "</vm_version>"
                ))).isEqualTo("21.0.1+12");
            }

            @Test
            @DisplayName("first vm_version block wins when more than one is present")
            void firstBlockWins() {
                assertThat(HotSpotHeaderExtractor.extractVmVersion(header(
                    "<vm_version>",
                    "<release>first</release>",
                    "</vm_version>",
                    "<vm_version>",
                    "<release>second</release>",
                    "</vm_version>"
                ))).isEqualTo("first");
            }
        }

        @Nested
        @DisplayName("when no value can be returned")
        class Absent {

            @ParameterizedTest(name = "[{index}] input = {0}")
            @NullAndEmptySource
            @DisplayName("null or empty header")
            void nullOrEmpty(List<NumberedLine> input) {
                assertThat(HotSpotHeaderExtractor.extractVmVersion(input)).isNull();
            }

            @Test
            @DisplayName("no <vm_version> element")
            void noVmVersion() {
                assertThat(HotSpotHeaderExtractor.extractVmVersion(header(
                    "<hotspot_log>",
                    "<tty>"
                ))).isNull();
            }

            @Test
            @DisplayName("<vm_version> without a <release> child")
            void noRelease() {
                assertThat(HotSpotHeaderExtractor.extractVmVersion(header(
                    "<vm_version>",
                    "<name>OpenJDK 64-Bit Server VM</name>",
                    "</vm_version>"
                ))).isNull();
            }

            @Test
            @DisplayName("<release> outside <vm_version>")
            void releaseOutsideBlock() {
                assertThat(HotSpotHeaderExtractor.extractVmVersion(header(
                    "<hotspot_log>",
                    "<release>1.0</release>",
                    "</hotspot_log>"
                ))).isNull();
            }

            @Test
            @DisplayName("blank <release> content")
            void blankRelease() {
                assertThat(HotSpotHeaderExtractor.extractVmVersion(header(
                    "<vm_version>",
                    "<release>",
                    "   ",
                    "</release>",
                    "</vm_version>"
                ))).isNull();
            }

            @Test
            @DisplayName("truncated header with no </release> closing tag")
            void truncatedRelease() {
                assertThat(HotSpotHeaderExtractor.extractVmVersion(header(
                    "<vm_version>",
                    "<release>",
                    "21.0.1+12"
                ))).isNull();
            }
        }
    }

    @Nested
    @DisplayName("full real -Xlog header")
    class RealHeader {

        @Test
        @DisplayName("vm version and classpath extracted from one header, body after <tty> ignored")
        void fullHeader() {
            List<NumberedLine> header = header(
                "<?xml version='1.0' encoding='UTF-8'?>",
                "<hotspot_log version='160 1' process='15592' time_ms='1732558294830'>",
                "<vm_version>",
                "<name>OpenJDK 64-Bit Server VM</name>",
                "<release>17.0.13+11-LTS</release>",
                "<info>OpenJDK 64-Bit Server VM (17.0.13+11-LTS) for windows-amd64 JRE, built on Oct 15 2024</info>",
                "</vm_version>",
                "<vm_arguments>",
                "<args>-Xlog:jit+compilation=debug -XX:+LogCompilation file=comp.xml</args>",
                "<command>com.example.Main</command>",
                "</vm_arguments>",
                "<properties>",
                "java.vm.specification.name=Java Virtual Machine Specification",
                "java.vm.version=17.0.13+11-LTS",
                "java.class.path=C:\\work\\app\\target\\classes;C:\\work\\lib\\dep.jar",
                "jdk.boot.class.path.append=",
                "java.vm.info=mixed mode, sharing",
                "</properties>",
                "<tty>",
                "<writer thread='3668'/>",
                "[0.042s][debug][jit] compilation log body starts here"
            );

            assertThat(HotSpotHeaderExtractor.extractVmVersion(header))
                .isEqualTo("17.0.13+11-LTS");
            assertThat(HotSpotHeaderExtractor.extractHeaderClasspath(header))
                .containsExactly("C:\\work\\app\\target\\classes", "C:\\work\\lib\\dep.jar");
        }

        @Test
        @DisplayName("real captured -Xlog header from resources")
        void realCapturedHeader() throws Exception {
            List<String> lines = Files.readAllLines(Path.of(
                Objects.requireNonNull(getClass().getResource("/hotspot-header-corretto17.log")).toURI()));

            AtomicLong id = new AtomicLong();
            List<NumberedLine> header = lines.stream()
                .map(line -> new NumberedLine(id.getAndIncrement(), line))
                .toList();

            assertThat(HotSpotHeaderExtractor.extractVmVersion(header))
                .isEqualTo("17.0.21+11-LTS");

            assertThat(HotSpotHeaderExtractor.extractHeaderClasspath(header)).containsExactly(
                "C:\\Users\\Asus\\IdeaProjects\\test-test\\target\\classes",
                "C:\\Users\\Asus\\.m2\\repository\\org\\liquibase\\liquibase-core\\5.0.4\\liquibase-core-5.0.4.jar",
                "C:\\Users\\Asus\\IdeaProjects\\test-test\\lib\\jitwatch-ui-1.7.0-shaded-win-x64.jar");
        }
    }
}
package com.observe.analysis.report;

import com.observe.domain.analysis.report.ParserInfoExtractor;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("ParserInfoExtractor classpath parsing and parser metadata")
class ParserInfoExtractorTest {

    private static final String WINDOWS_CLASSPATH =
        "C:\\app\\application.jar;C:\\Program Files\\app\\lib\\dependency.jar;D:\\data\\classes";

    @Test
    @DisplayName("PARSER_VERSION matches the jitwatch dependency version declared in pom.xml")
    void test_parser_version_matches_the_jitwatch_dependency_version() throws IOException {
        String pom = Files.readString(Path.of("pom.xml"));

        Matcher matcher = Pattern.compile("<jitwatch\\.version>([^<]+)</jitwatch\\.version>").matcher(pom);
        assertThat(matcher.find()).as("a <jitwatch.version> property in pom.xml").isTrue();

        assertThat(ParserInfoExtractor.PARSER_VERSION)
            .as("ParserInfoExtractor.PARSER_VERSION must match the jitwatch.version property in pom.xml")
            .isEqualTo(matcher.group(1).trim());
    }

    @Test
    @DisplayName("a Windows classpath keeps spaces and splits on semicolons on any platform")
    void test_windows_classpath_is_parsed_independently_of_the_local_os() {
        assertThat(ParserInfoExtractor.splitClasspathEntries(WINDOWS_CLASSPATH))
            .containsExactly(
                "C:\\app\\application.jar",
                "C:\\Program Files\\app\\lib\\dependency.jar",
                "D:\\data\\classes");
    }

    @Test
    @DisplayName("a single Windows drive path is one entry")
    void test_single_windows_drive_path_is_not_split_at_the_drive_colon() {
        assertThat(ParserInfoExtractor.splitClasspathEntries("C:\\app\\application.jar"))
            .containsExactly("C:\\app\\application.jar");
    }

    @Test
    @DisplayName("Unix classpaths split on colons")
    void test_unix_classpath_is_split_on_colons() {
        assertThat(ParserInfoExtractor.splitClasspathEntries("/opt/app/application.jar:/opt/app/lib/dependency.jar"))
            .containsExactly("/opt/app/application.jar", "/opt/app/lib/dependency.jar");
    }

    @Test
    @DisplayName("multiple entries keep their order")
    void test_multiple_entries_keep_order() {
        assertThat(ParserInfoExtractor.splitClasspathEntries("one.jar;two.jar;three.jar"))
            .containsExactly("one.jar", "two.jar", "three.jar");
    }

    @Test
    @DisplayName("paths containing spaces are preserved")
    void test_paths_with_spaces_are_preserved() {
        assertThat(ParserInfoExtractor.splitClasspathEntries("/opt/my app/lib/a.jar:/opt/my app/lib/b.jar"))
            .containsExactly("/opt/my app/lib/a.jar", "/opt/my app/lib/b.jar");
    }

    @Test
    @DisplayName("missing, null and blank classpaths produce no entries")
    void test_empty_or_missing_classpath_produces_no_entries() {
        assertThat(ParserInfoExtractor.splitClasspathEntries(null)).isEmpty();
        assertThat(ParserInfoExtractor.splitClasspathEntries("")).isEmpty();
        assertThat(ParserInfoExtractor.splitClasspathEntries("   ")).isEmpty();
    }

    @Test
    @DisplayName("vmVersion is read from the multi-line <release> block the JVM writes")
    void test_vm_version_is_extracted_from_the_multiline_release_block() {
        List<String> header = List.of(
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
            "<tty>");

        assertThat(ParserInfoExtractor.extractVmVersion(header)).isEqualTo("27.0.1.0.3+1-2");
    }

    @Test
    @DisplayName("vmVersion handles a single-line <release> element")
    void test_vm_version_is_extracted_from_a_single_line_release_element() {
        List<String> header = List.of(
            "<vm_version>",
            "<release>17.0.2+8</release>",
            "</vm_version>");

        assertThat(ParserInfoExtractor.extractVmVersion(header)).isEqualTo("17.0.2+8");
    }

    @Test
    @DisplayName("vmVersion is null when the header has no <vm_version><release> block")
    void test_vm_version_is_null_without_a_release_block() {
        assertThat(ParserInfoExtractor.extractVmVersion(List.of("<hotspot_log>", "<tty>"))).isNull();
        assertThat(ParserInfoExtractor.extractVmVersion(List.of())).isNull();
        assertThat(ParserInfoExtractor.extractVmVersion(null)).isNull();
    }

    @Test
    @DisplayName("a release element outside <vm_version> is ignored")
    void test_release_outside_the_vm_version_block_is_ignored() {
        List<String> header = List.of(
            "<hotspot_log>",
            "<release>1.0</release>",
            "</hotspot_log>");

        assertThat(ParserInfoExtractor.extractVmVersion(header)).isNull();
    }

    @Test
    @DisplayName("an empty <release> block yields null")
    void test_empty_release_block_yields_null() {
        List<String> header = List.of(
            "<vm_version>",
            "<release>",
            "</release>",
            "</vm_version>");

        assertThat(ParserInfoExtractor.extractVmVersion(header)).isNull();
    }
}

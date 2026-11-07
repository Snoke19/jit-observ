package com.observe.analysis.report;

import com.observe.domain.analysis.report.ParserInfoExtractor;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("ParserInfoExtractor classpath parsing")
class ParserInfoExtractorTest {

    private static final String WINDOWS_CLASSPATH =
        "C:\\app\\application.jar;C:\\Program Files\\app\\lib\\dependency.jar;D:\\data\\classes";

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
}

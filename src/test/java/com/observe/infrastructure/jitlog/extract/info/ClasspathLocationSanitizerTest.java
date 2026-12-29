package com.observe.infrastructure.jitlog.extract.info;

import com.observe.infrastructure.jitlog.extract.info.sanitizer.ClasspathLocationRule;
import com.observe.infrastructure.jitlog.extract.info.sanitizer.ClasspathLocationSanitizer;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ClasspathLocationSanitizerTest {
    private final ClasspathLocationSanitizer sanitizer = new ClasspathLocationSanitizer(ClasspathLocationRule.standardRules());

    @Test
    void only_configured_rules_are_used() {
        ClasspathLocationSanitizer mavenOnly = new ClasspathLocationSanitizer(List.of(ClasspathLocationRule.maven()));

        assertThat(mavenOnly.sanitize("/home/alex/.m2/repository/org/lib.jar")).isEqualTo("maven:org/lib.jar");
        assertThat(mavenOnly.sanitize("/home/alex/project/target/classes")).isEqualTo(".../classes");
        assertThat(mavenOnly.sanitize("/home/alex/.gradle/caches/modules-2/files-2.1/lib.jar")).isEqualTo(".../lib.jar");
    }

    @Test
    void supports_custom_rules_in_order_and_an_empty_configuration() {
        ClasspathLocationSanitizer custom = new ClasspathLocationSanitizer(List.of(
            ClasspathLocationRule.matching("(?:^|/)custom-output/(.+)$", "custom:"),
            ClasspathLocationRule.build()));

        assertThat(custom.sanitize("C:\\Users\\alex\\custom-output\\app.jar")).isEqualTo("custom:app.jar");
        assertThat(custom.sanitize("/home/alex/project/build/classes")).isEqualTo("build/classes");
        assertThat(new ClasspathLocationSanitizer(List.of()).sanitize("/home/alex/project/build/classes")).isEqualTo(".../classes");
    }

    @Test
    void sanitizes_maven_repositories_on_both_platforms() {
        assertThat(sanitizer.sanitize("C:\\Users\\Alex\\.M2\\Repository\\org\\example\\lib\\1.0\\lib-1.0.jar"))
            .isEqualTo("maven:org/example/lib/1.0/lib-1.0.jar");
        assertThat(sanitizer.sanitize("/home/alex/.m2/repository/org/example/lib/1.0/lib-1.0.jar"))
            .isEqualTo("maven:org/example/lib/1.0/lib-1.0.jar");
    }

    @Test
    void retains_gradle_artifact_coordinates_and_hash() {
        assertThat(sanitizer.sanitize("C:\\Users\\Alex\\.gradle\\caches\\modules-2\\files-2.1\\org.example\\lib\\1.0\\abc123\\lib-1.0.jar"))
            .isEqualTo("gradle:org.example/lib/1.0/abc123/lib-1.0.jar");
        assertThat(sanitizer.sanitize("/home/alex/.gradle/caches/modules-2/files-2.1/org.example/lib/1.0/abc123/lib-1.0.jar"))
            .isEqualTo("gradle:org.example/lib/1.0/abc123/lib-1.0.jar");
    }

    @Test
    void retains_build_output_paths_without_workspace_prefixes() {
        assertThat(sanitizer.sanitize("C:\\Users\\Alex\\project\\target\\classes"))
            .isEqualTo("target/classes");
        assertThat(sanitizer.sanitize("/home/alex/project/build/classes/java/main"))
            .isEqualTo("build/classes/java/main");
        assertThat(sanitizer.sanitize("/Users/alex/project/out/production"))
            .isEqualTo("out/production");
        assertThat(sanitizer.sanitize("/home/alex/target/classes/../../private/secret.jar"))
            .isEqualTo(".../secret.jar");
        assertThat(sanitizer.sanitize("/home/alex/target/classes-old"))
            .isEqualTo(".../classes-old");
    }

    @Test
    void unknown_absolute_and_drive_relative_paths_keep_only_the_filename() {
        assertThat(sanitizer.sanitize("C:\\Users\\Alex\\custom\\library.jar"))
            .isEqualTo(".../library.jar");
        assertThat(sanitizer.sanitize("/home/alex/private/library.jar"))
            .isEqualTo(".../library.jar");
        assertThat(sanitizer.sanitize("C:Users\\Alex\\library.jar"))
            .isEqualTo(".../library.jar");
        assertThat(sanitizer.sanitize("C:library.jar")).isEqualTo(".../library.jar");
        assertThat(sanitizer.sanitize("\\\\server\\share\\private\\library.jar"))
            .isEqualTo(".../library.jar");
    }

    @Test
    void handles_file_uris_and_encoded_separators() {
        assertThat(sanitizer.sanitize("FILE:///C:/Users/Alex/project/target/classes/"))
            .isEqualTo("target/classes");
        assertThat(sanitizer.sanitize("file:/home/alex/.m2/repository/org/lib/a%20b.jar"))
            .isEqualTo("maven:org/lib/a b.jar");
        assertThat(sanitizer.sanitize("file://server/share/private/a.jar"))
            .isEqualTo(".../a.jar");
        assertThat(sanitizer.sanitize("file:%2Fhome%2Falex%2Fa.jar"))
            .isEqualTo(".../a.jar");
        assertThat(sanitizer.sanitize("file:/home/alex/%zz")).isEqualTo("...");
    }

    @Test
    void does_not_expose_unc_server_or_share_names() {
        assertThat(sanitizer.sanitize("//private-server")).isEqualTo("...");
        assertThat(sanitizer.sanitize("//private-server/private-share/")).isEqualTo("...");
        assertThat(sanitizer.sanitize("file:////private-server/private-share/")).isEqualTo("...");
        assertThat(sanitizer.sanitize("./C:/Users/Alex/lib.jar")).isEqualTo(".../lib.jar");
    }

    @Test
    void handles_relative_and_missing_values() {
        assertThat(sanitizer.sanitize("./libs\\a.jar")).isEqualTo("libs/a.jar");
        assertThat(sanitizer.sanitize("../libs/a.jar")).isEqualTo("../libs/a.jar");
        assertThat(sanitizer.sanitize(null)).isNull();
        assertThat(sanitizer.sanitize("  ")).isEqualTo("  ");
    }

    @Test
    void root_only_paths_collapse_to_a_bare_ellipsis() {
        assertThat(sanitizer.sanitize("/")).isEqualTo("...");
        assertThat(sanitizer.sanitize("C:/")).isEqualTo("...");
        assertThat(sanitizer.sanitize("C:\\")).isEqualTo("...");
        assertThat(sanitizer.sanitize("file:")).isEqualTo("...");
        assertThat(sanitizer.sanitize("file:/")).isEqualTo("...");
        assertThat(sanitizer.sanitize("file:///")).isEqualTo("...");
    }

    @Test
    void dot_segment_only_paths_collapse_to_a_bare_ellipsis() {
        assertThat(sanitizer.sanitize("/./")).isEqualTo("...");
        assertThat(sanitizer.sanitize("C:/./")).isEqualTo("...");
        assertThat(sanitizer.sanitize("file:/./")).isEqualTo("...");
    }

    @Test
    void filename_only_discards_trailing_slashes() {
        assertThat(sanitizer.sanitize("/home/alex/private/library.jar/")).isEqualTo(".../library.jar");
        assertThat(sanitizer.sanitize("//server/share/private/library.jar/")).isEqualTo(".../library.jar");
        assertThat(sanitizer.sanitize("//server/share/private/dir/")).isEqualTo(".../dir");
    }

    @Test
    void dot_dot_segments_resolve_against_previous_segments() {
        assertThat(sanitizer.sanitize("/home/alex/private/../secret.jar")).isEqualTo(".../secret.jar");
        assertThat(sanitizer.sanitize("libs/../a.jar")).isEqualTo("a.jar");
        assertThat(sanitizer.sanitize("C:/Users/Alex/../secret.jar")).isEqualTo(".../secret.jar");
    }

    @Test
    void dot_dot_above_root_is_dropped_for_absolute_paths() {
        assertThat(sanitizer.sanitize("/../secret.jar")).isEqualTo(".../secret.jar");
        assertThat(sanitizer.sanitize("/../../secret.jar")).isEqualTo(".../secret.jar");
        assertThat(sanitizer.sanitize("/home/../../secret.jar")).isEqualTo(".../secret.jar");
        assertThat(sanitizer.sanitize("file:/../secret.jar")).isEqualTo(".../secret.jar");
    }

    @Test
    void leading_dot_dot_segments_are_kept_for_relative_paths() {
        assertThat(sanitizer.sanitize("../../libs/a.jar")).isEqualTo("../../libs/a.jar");
        assertThat(sanitizer.sanitize("libs/../../a.jar")).isEqualTo("../a.jar");
        assertThat(sanitizer.sanitize("../libs/../a.jar")).isEqualTo("../a.jar");
    }

    @Test
    void rejects_patterns_without_capture_groups() {
        assertThatThrownBy(() -> new ClasspathLocationRule(Pattern.compile("no/group/here"), "prefix"))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessage("Location rule requires a capture group");
    }

    @Test
    void rejects_patterns_with_only_non_capturing_groups() {
        assertThatThrownBy(() -> ClasspathLocationRule.matching("(?:^|/)output/$", "prefix"))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessage("Location rule requires a capture group");
    }

    @Test
    void rejects_null_pattern_and_prefix() {
        assertThatThrownBy(() -> new ClasspathLocationRule(null, "prefix"))
            .isInstanceOf(NullPointerException.class)
            .hasMessage("pattern");
        assertThatThrownBy(() -> new ClasspathLocationRule(Pattern.compile("(a)"), null))
            .isInstanceOf(NullPointerException.class)
            .hasMessage("prefix");
    }

    @Test
    void accepts_patterns_with_a_capture_group() {
        ClasspathLocationRule rule = ClasspathLocationRule.matching("(?:^|/)output/(.+)$", "out:");

        assertThat(rule.apply("output/file.jar")).isEqualTo("out:file.jar");
        assertThat(rule.apply("unrelated/path")).isNull();
    }

    @Test
    void accepts_patterns_with_multiple_capture_groups() {
        ClasspathLocationRule rule = ClasspathLocationRule.matching("(?:^|/)output/(.+)/(.+)$", "out:");

        assertThat(rule.apply("output/a/b")).isEqualTo("out:a");
    }

    @Test
    void accepts_named_capture_groups() {
        ClasspathLocationRule rule = ClasspathLocationRule.matching("(?:^|/)output/(?<file>.+)$", "out:");

        assertThat(rule.apply("output/a.jar")).isEqualTo("out:a.jar");
    }

    @Test
    void rejects_escaped_parentheses_that_are_not_groups() {
        assertThatThrownBy(() -> ClasspathLocationRule.matching("literal\\(group\\)", "prefix"))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessage("Location rule requires a capture group");
    }

    @Test
    void returns_null_when_the_capture_group_did_not_participate() {
        ClasspathLocationRule rule = ClasspathLocationRule.matching("(foo)?bar", "out:");

        assertThat(rule.apply("bar")).isNull();
        assertThat(rule.apply("foobar")).isEqualTo("out:foo");
    }

    @Test
    void returns_null_when_the_capture_group_is_blank() {
        ClasspathLocationRule rule = ClasspathLocationRule.matching("(.*)", "out:");

        assertThat(rule.apply("")).isNull();
        assertThat(rule.apply("   ")).isNull();
        assertThat(rule.apply("file.jar")).isEqualTo("out:file.jar");
    }
}

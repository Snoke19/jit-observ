package com.observe.infrastructure.jitlog.extract.info;

import com.observe.infrastructure.jitlog.extract.info.sanitizer.ClasspathLocationRule;
import org.junit.jupiter.api.Test;

import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ClasspathLocationRuleTest {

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
}

package com.observe.domain.analysis.report.methods;

import com.chrisnewland.jitwatch.model.Tag;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class TagValuesTest {

    private static Tag tagWith(String attr, String value) {
        return new Tag("task", attr + "='" + value + "'", true);
    }

    @Test
    void parses_truthy_and_falsy_booleans_with_whitespace_and_case() {
        assertThat(TagValues.bool(tagWith("blocking", "1"), "blocking")).isTrue();
        assertThat(TagValues.bool(tagWith("blocking", "true"), "blocking")).isTrue();
        assertThat(TagValues.bool(tagWith("blocking", "TRUE"), "blocking")).isTrue();
        assertThat(TagValues.bool(tagWith("blocking", "  True  "), "blocking")).isTrue();
        assertThat(TagValues.bool(tagWith("blocking", " 1 "), "blocking")).isTrue();

        assertThat(TagValues.bool(tagWith("blocking", "0"), "blocking")).isFalse();
        assertThat(TagValues.bool(tagWith("blocking", "false"), "blocking")).isFalse();
        assertThat(TagValues.bool(tagWith("blocking", "FALSE"), "blocking")).isFalse();
        assertThat(TagValues.bool(tagWith("blocking", "  False "), "blocking")).isFalse();
        assertThat(TagValues.bool(tagWith("blocking", " 0 "), "blocking")).isFalse();
    }

    @Test
    void parses_stamps_with_fractional_precision_and_prefers_stamp_completed() {
        assertThat(TagValues.stampSeconds(tagWith("stamp", "1.732"))).isEqualTo(1.732);
        assertThat(TagValues.stampSeconds(tagWith("stamp", "0.000125"))).isEqualTo(0.000125);
        assertThat(TagValues.stampSeconds(new Tag("task_queued", "stamp='1.0' stamp_completed='1.5'", true)))
            .isEqualTo(1.5);
    }

    @Test
    void returns_null_for_missing_or_unparseable_stamps() {
        assertThat(TagValues.stampSeconds(null)).isNull();
        assertThat(TagValues.stampSeconds(new Tag("task", "", true))).isNull();
        assertThat(TagValues.stampSeconds(tagWith("stamp", ""))).isNull();
        assertThat(TagValues.stampSeconds(tagWith("stamp", "xyz"))).isNull();
    }

    @Test
    void returns_null_for_missing_empty_or_invalid_booleans() {
        assertThat(TagValues.bool(null, "blocking")).isNull();
        assertThat(TagValues.bool(new Tag("task", "", true), "blocking")).isNull();
        assertThat(TagValues.bool(tagWith("blocking", ""), "blocking")).isNull();
        assertThat(TagValues.bool(tagWith("blocking", "   "), "blocking")).isNull();
        assertThat(TagValues.bool(tagWith("blocking", "yes"), "blocking")).isNull();
        assertThat(TagValues.bool(tagWith("blocking", "2"), "blocking")).isNull();
    }
}

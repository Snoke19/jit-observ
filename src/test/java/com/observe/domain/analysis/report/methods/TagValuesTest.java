package com.observe.domain.analysis.report.methods;

import com.chrisnewland.jitwatch.model.Tag;
import com.observe.infrastructure.jitlog.extract.TagValues;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class TagValuesTest {

    @Test
    void converts_snapshot_attributes_using_the_same_rules_as_tags() {
        Map<String, String> attributes = Map.of("level", " 3 ", "compiler", "c2", "invalid", "abc", "empty", "");

        assertThat(TagValues.intAttribute(attributes, "level"))
            .isEqualTo(TagValues.intValue(tagWith("level", " 3 "), "level"));
        assertThat(TagValues.stringAttribute(attributes, "compiler")).isEqualTo("c2");
        assertThat(TagValues.intAttribute(attributes, "invalid")).isNull();
        assertThat(TagValues.intAttribute(attributes, "empty")).isNull();
        assertThat(TagValues.stringAttribute(attributes, "empty")).isNull();
        assertThat(TagValues.intAttribute(null, "level")).isNull();
        assertThat(TagValues.stringAttribute(null, "compiler")).isNull();
    }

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
        assertThat(TagValues.stampMillis(tagWith("stamp", "1.732"))).isEqualTo(1732.0);
        assertThat(TagValues.stampMillis(tagWith("stamp", "0.000125"))).isEqualTo(0.125);
        assertThat(TagValues.stampMillis(new Tag("task_queued", "stamp='1.0' stamp_completed='1.5'", true)))
            .isEqualTo(1500.0);
    }

    @Test
    void converts_seconds_to_millis_preserving_fractional_precision() {
        // 10.123456 seconds → ~10123.456 milliseconds (double precision)
        assertThat(TagValues.stampMillis(tagWith("stamp", "10.123456")))
            .isCloseTo(10123.456, org.assertj.core.data.Offset.offset(0.001));
    }

    @Test
    void returns_null_for_missing_or_unparseable_stamps() {
        assertThat(TagValues.stampMillis(null)).isNull();
        assertThat(TagValues.stampMillis(new Tag("task", "", true))).isNull();
        assertThat(TagValues.stampMillis(tagWith("stamp", ""))).isNull();
        assertThat(TagValues.stampMillis(tagWith("stamp", "xyz"))).isNull();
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

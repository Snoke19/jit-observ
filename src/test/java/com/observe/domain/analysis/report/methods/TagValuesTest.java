package com.observe.domain.analysis.report.methods;

import com.chrisnewland.jitwatch.model.Tag;
import com.observe.infrastructure.jitlog.extract.TagNumbers;
import com.observe.infrastructure.jitlog.extract.TagStamps;
import com.observe.infrastructure.jitlog.extract.TagStrings;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class TagValuesTest {

    @Test
    void converts_snapshot_attributes_using_the_same_rules_as_tags() {
        Map<String, String> attributes = Map.of("level", " 3 ", "compiler", "c2", "invalid", "abc", "empty", "");

        assertThat(TagNumbers.intAttribute(attributes, "level"))
            .isEqualTo(TagNumbers.intValue(tagWith("level", " 3 "), "level"));
        assertThat(TagStrings.stringAttribute(attributes, "compiler")).isEqualTo("c2");
        assertThat(TagNumbers.intAttribute(attributes, "invalid")).isNull();
        assertThat(TagNumbers.intAttribute(attributes, "empty")).isNull();
        assertThat(TagStrings.stringAttribute(attributes, "empty")).isNull();
        assertThat(TagNumbers.intAttribute(null, "level")).isNull();
        assertThat(TagStrings.stringAttribute(null, "compiler")).isNull();
    }

    private static Tag tagWith(String attr, String value) {
        return new Tag("task", attr + "='" + value + "'", true);
    }

    @Test
    void parses_truthy_and_falsy_booleans_with_whitespace_and_case() {
        assertThat(TagStrings.bool(tagWith("blocking", "1"), "blocking")).isTrue();
        assertThat(TagStrings.bool(tagWith("blocking", "true"), "blocking")).isTrue();
        assertThat(TagStrings.bool(tagWith("blocking", "TRUE"), "blocking")).isTrue();
        assertThat(TagStrings.bool(tagWith("blocking", "  True  "), "blocking")).isTrue();
        assertThat(TagStrings.bool(tagWith("blocking", " 1 "), "blocking")).isTrue();

        assertThat(TagStrings.bool(tagWith("blocking", "0"), "blocking")).isFalse();
        assertThat(TagStrings.bool(tagWith("blocking", "false"), "blocking")).isFalse();
        assertThat(TagStrings.bool(tagWith("blocking", "FALSE"), "blocking")).isFalse();
        assertThat(TagStrings.bool(tagWith("blocking", "  False  "), "blocking")).isFalse();
        assertThat(TagStrings.bool(tagWith("blocking", " 0 "), "blocking")).isFalse();
    }

    @Test
    void parses_stamps_with_fractional_precision_and_prefers_stamp_completed() {
        assertThat(TagStamps.stampMillis(tagWith("stamp", "1.732"))).isEqualTo(1732.0);
        assertThat(TagStamps.stampMillis(tagWith("stamp", "0.000125"))).isEqualTo(0.125);
        assertThat(TagStamps.stampMillis(new Tag("task_queued", "stamp='1.0' stamp_completed='1.5'", true)))
            .isEqualTo(1500.0);
    }

    @Test
    void converts_seconds_to_millis_preserving_fractional_precision() {
        // 10.123456 seconds → ~10123.456 milliseconds (double precision)
        assertThat(TagStamps.stampMillis(tagWith("stamp", "10.123456")))
            .isCloseTo(10123.456, org.assertj.core.data.Offset.offset(0.001));
    }

    @Test
    void returns_null_for_missing_or_unparseable_stamps() {
        assertThat(TagStamps.stampMillis(null)).isNull();
        assertThat(TagStamps.stampMillis(new Tag("task", "", true))).isNull();
        assertThat(TagStamps.stampMillis(tagWith("stamp", ""))).isNull();
        assertThat(TagStamps.stampMillis(tagWith("stamp", "xyz"))).isNull();
    }

    @Test
    void returns_null_for_missing_empty_or_invalid_booleans() {
        assertThat(TagStrings.bool(null, "blocking")).isNull();
        assertThat(TagStrings.bool(new Tag("task", "", true), "blocking")).isNull();
        assertThat(TagStrings.bool(tagWith("blocking", ""), "blocking")).isNull();
        assertThat(TagStrings.bool(tagWith("blocking", "   "), "blocking")).isNull();
        assertThat(TagStrings.bool(tagWith("blocking", "yes"), "blocking")).isNull();
        assertThat(TagStrings.bool(tagWith("blocking", "2"), "blocking")).isNull();
    }
}

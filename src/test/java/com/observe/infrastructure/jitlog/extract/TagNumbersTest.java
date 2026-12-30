package com.observe.infrastructure.jitlog.extract;

import com.chrisnewland.jitwatch.model.Tag;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

public class TagNumbersTest {

    @Test
    void converts_snapshot_attributes_using_the_same_rules_as_tags() {
        Map<String, String> attributes = Map.of("level", " 3 ", "compiler", "c2", "invalid", "abc", "empty", "");

        assertThat(TagNumbers.intAttribute(attributes, "level")).isEqualTo(TagNumbers.intValue(tagWithLevel3(), "level"));
        assertThat(TagNumbers.intAttribute(attributes, "invalid")).isNull();
        assertThat(TagNumbers.intAttribute(attributes, "empty")).isNull();
        assertThat(TagNumbers.intAttribute(null, "level")).isNull();
    }

    @Test
    void int_value_of_tag_with_level_3_actually_equals_three() {
        assertThat(TagNumbers.intValue(tagWithLevel3(), "level")).isEqualTo(3);
    }

    @Test
    void long_value_parses_a_trimmed_numeric_tag_attribute() {
        Tag tag = new Tag("task", "stamp='  42  '", true);

        assertThat(TagNumbers.longValue(tag, "stamp")).isEqualTo(42L);
    }

    @Test
    void long_value_supports_values_beyond_the_int_range() {
        Tag tag = new Tag("task", "stamp='9999999999'", true);

        assertThat(TagNumbers.longValue(tag, "stamp")).isEqualTo(9_999_999_999L);
    }

    @Test
    void long_value_returns_null_for_a_non_numeric_attribute() {
        Tag tag = new Tag("task", "stamp='not-a-number'", true);

        assertThat(TagNumbers.longValue(tag, "stamp")).isNull();
    }

    @Test
    void long_value_returns_null_for_a_blank_attribute_value() {
        Tag tag = new Tag("task", "stamp='   '", true);

        assertThat(TagNumbers.longValue(tag, "stamp")).isNull();
    }

    @Test
    void long_value_returns_null_when_tag_is_null() {
        assertThat(TagNumbers.longValue(null, "stamp")).isNull();
    }

    @Test
    void int_value_returns_null_when_tag_is_null() {
        assertThat(TagNumbers.intValue(null, "level")).isNull();
    }

    @Test
    void int_value_returns_null_for_a_value_that_overflows_int_range() {
        Tag tag = new Tag("task", "level='99999999999'", true);

        assertThat(TagNumbers.intValue(tag, "level")).isNull();
    }

    @Test
    void int_value_returns_null_when_the_tag_does_not_have_the_attribute_at_all() {
        Tag tag = new Tag("task", "compiler='c2'", true);

        assertThat(TagNumbers.intValue(tag, "level")).isNull();
    }

    @Test
    void int_attribute_returns_null_when_the_map_does_not_have_the_key_at_all() {
        Map<String, String> attributes = Map.of("other", "5");

        assertThat(TagNumbers.intAttribute(attributes, "level")).isNull();
    }

    @Test
    void int_attribute_returns_null_for_a_whitespace_only_value_distinct_from_empty_string() {
        Map<String, String> attributes = Map.of("level", "   ");

        assertThat(TagNumbers.intAttribute(attributes, "level")).isNull();
    }

    @Test
    void int_value_and_int_attribute_accept_an_explicit_leading_plus_sign() {
        Tag tag = new Tag("task", "level='+5'", true);
        Map<String, String> attributes = Map.of("level", "+5");

        assertThat(TagNumbers.intValue(tag, "level")).isEqualTo(5);
        assertThat(TagNumbers.intAttribute(attributes, "level")).isEqualTo(5);
    }

    @Test
    void int_value_and_int_attribute_accept_negative_numbers() {
        Tag tag = new Tag("task", "level='-7'", true);
        Map<String, String> attributes = Map.of("level", "-7");

        assertThat(TagNumbers.intValue(tag, "level")).isEqualTo(-7);
        assertThat(TagNumbers.intAttribute(attributes, "level")).isEqualTo(-7);
    }

    @Test
    void int_value_returns_null_for_a_value_with_internal_whitespace() {
        Tag tag = new Tag("task", "level='3 4'", true);

        assertThat(TagNumbers.intValue(tag, "level")).isNull();
    }

    @Test
    void long_value_returns_null_for_an_empty_attribute_value() {
        Tag tag = new Tag("task", "stamp=''", true);

        assertThat(TagNumbers.longValue(tag, "stamp")).isNull();
    }

    @Test
    void int_value_returns_null_for_an_empty_attribute_value() {
        Tag tag = new Tag("task", "level=''", true);

        assertThat(TagNumbers.intValue(tag, "level")).isNull();
    }

    @Test
    void int_value_returns_null_for_a_whitespace_only_attribute_value() {
        Tag tag = new Tag("task", "level='   '", true);

        assertThat(TagNumbers.intValue(tag, "level")).isNull();
    }

    private static Tag tagWithLevel3() {
        return new Tag("task", "level='" + " 3 " + "'", true);
    }
}

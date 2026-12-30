package com.observe.infrastructure.jitlog.extract;

import com.chrisnewland.jitwatch.model.Tag;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class TagStringsTest {

    private static Tag tag(String attributes) {
        return new Tag("task", attributes, true);
    }

    @Test
    void string_returns_null_for_a_null_tag() {
        assertThat(TagStrings.string(null, "level")).isNull();
    }

    @Test
    void string_returns_the_attribute_value_from_a_tag() {
        assertThat(TagStrings.string(tag("compiler='c2'"), "compiler")).isEqualTo("c2");
    }

    @Test
    void string_returns_null_when_the_tag_does_not_have_the_attribute_at_all() {
        assertThat(TagStrings.string(tag("compiler='c2'"), "level")).isNull();
    }

    @Test
    void string_attribute_returns_null_for_a_null_map() {
        assertThat(TagStrings.stringAttribute(null, "level")).isNull();
    }

    @Test
    void string_attribute_returns_null_when_the_map_does_not_have_the_key_at_all() {
        assertThat(TagStrings.stringAttribute(Map.of("other", "x"), "level")).isNull();
    }

    @Test
    void string_attribute_returns_null_for_an_empty_string_value() {
        assertThat(TagStrings.stringAttribute(Map.of("level", ""), "level")).isNull();
    }

    @Test
    void string_attribute_does_not_trim_the_returned_value() {
        assertThat(TagStrings.stringAttribute(Map.of("level", " 3 "), "level")).isEqualTo(" 3 ");
    }

    @Test
    void string_attribute_treats_a_whitespace_only_value_as_present_not_blank() {
        assertThat(TagStrings.stringAttribute(Map.of("level", "   "), "level")).isEqualTo("   ");
    }

    @Test
    void bool_returns_null_for_a_null_tag() {
        assertThat(TagStrings.bool(null, "flag")).isNull();
    }

    @Test
    void bool_returns_null_when_the_tag_does_not_have_the_attribute_at_all() {
        assertThat(TagStrings.bool(tag("compiler='c2'"), "flag")).isNull();
    }

    @Test
    void bool_parses_true_and_the_literal_one() {
        assertThat(TagStrings.bool(tag("flag='true'"), "flag")).isTrue();
        assertThat(TagStrings.bool(tag("flag='1'"), "flag")).isTrue();
    }

    @Test
    void bool_parses_false_and_the_literal_zero() {
        assertThat(TagStrings.bool(tag("flag='false'"), "flag")).isFalse();
        assertThat(TagStrings.bool(tag("flag='0'"), "flag")).isFalse();
    }

    @Test
    void bool_is_case_insensitive_and_trims_surrounding_whitespace() {
        assertThat(TagStrings.bool(tag("flag='  TrUe  '"), "flag")).isTrue();
        assertThat(TagStrings.bool(tag("flag='FALSE'"), "flag")).isFalse();
    }

    @Test
    void bool_returns_null_for_an_unrecognized_value() {
        assertThat(TagStrings.bool(tag("flag='yes'"), "flag")).isNull();
    }

    @Test
    void bool_returns_null_for_an_empty_value() {
        assertThat(TagStrings.bool(tag("flag=''"), "flag")).isNull();
    }

    @Test
    void bool_returns_null_for_a_whitespace_only_value() {
        assertThat(TagStrings.bool(tag("flag='   '"), "flag")).isNull();
    }
}
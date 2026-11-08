package com.observe.analysis.parser;

import com.observe.domain.analysis.parser.LogFormat;
import com.observe.domain.analysis.parser.ParseConfiguration;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("ParseConfiguration request-field parsing")
class ParseConfigurationTest {

    @Test
    @DisplayName("no location field means null: no locations")
    void test_no_location_field_means_null() {
        assertThat(ParseConfiguration.parseLocationList(null)).isNull();
        assertThat(ParseConfiguration.parseLocationList(List.of())).isNull();
    }

    @Test
    @DisplayName("repeated fields and comma-separated values are both accepted")
    void test_repeated_and_comma_separated_values() {
        assertThat(ParseConfiguration.parseLocationList(List.of("a", "b")))
            .containsExactly("a", "b");
        assertThat(ParseConfiguration.parseLocationList(List.of("a,b,c")))
            .containsExactly("a", "b", "c");
        assertThat(ParseConfiguration.parseLocationList(List.of(" a , b ", "c")))
            .containsExactly("a", "b", "c");
    }

    @Test
    @DisplayName("blank entries are dropped; an all-blank list means no locations")
    void test_blank_entries_are_dropped() {
        assertThat(ParseConfiguration.parseLocationList(List.of(" , "))).isNull();
        assertThat(ParseConfiguration.parseLocationList(List.of("a,,b"))).containsExactly("a", "b");
    }

    @Test
    @DisplayName("omitted includeJdkSources stays distinguishable from explicit false")
    void test_include_jdk_sources_omission_stays_null() {
        assertThat(ParseConfiguration.parseIncludeJdkSources(null)).isNull();
        assertThat(ParseConfiguration.parseIncludeJdkSources("  ")).isNull();
        assertThat(ParseConfiguration.parseIncludeJdkSources("true")).isTrue();
        assertThat(ParseConfiguration.parseIncludeJdkSources("TRUE")).isTrue();
        assertThat(ParseConfiguration.parseIncludeJdkSources("false")).isFalse();
    }

    @Test
    @DisplayName("a non-boolean includeJdkSources value is rejected")
    void test_non_boolean_include_jdk_sources_is_rejected() {
        assertThatThrownBy(() -> ParseConfiguration.parseIncludeJdkSources("maybe"))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessage("Invalid 'includeJdkSources' value: 'maybe'. Expected 'true' or 'false'");
    }

    @Test
    @DisplayName("the record keeps omission and explicit false distinguishable")
    void test_record_defaults() {
        assertThat(new ParseConfiguration(null, null, null, null, null, null, null).includeJdkSourcesOrDefault()).isTrue();
        assertThat(new ParseConfiguration(null, null, null, null, null, false, null).includeJdkSourcesOrDefault()).isFalse();
        assertThat(new ParseConfiguration(null, null, null, null, null, null, null).logFormatOrDefault()).isEqualTo(LogFormat.HOTSPOT);
        assertThat(new ParseConfiguration(LogFormat.J9, null, null, null, null, null, null).logFormatOrDefault()).isEqualTo(LogFormat.J9);
    }
}

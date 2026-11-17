package com.observe.domain.analysis.parser;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class LogFormatTest {

    private static Stream<Arguments> logFormats() {
        return Stream.of(
            Arguments.of(LogFormat.HOTSPOT, "HotSpot LogCompilation"),
            Arguments.of(LogFormat.J9, "IBM J9 verbose GC / JIT log"),
            Arguments.of(LogFormat.GRAAL, "GraalVM compiler log")
        );
    }

    @Test
    void test_null_and_blank_mean_omitted() {
        assertThat(LogFormat.parse(null)).isNull();
        assertThat(LogFormat.parse("")).isNull();
        assertThat(LogFormat.parse("   ")).isNull();
    }

    @Test
    void test_known_keys_are_matched_case_insensitively() {
        assertThat(LogFormat.parse("hotspot")).isEqualTo(LogFormat.HOTSPOT);
        assertThat(LogFormat.parse("HOTSPOT")).isEqualTo(LogFormat.HOTSPOT);
        assertThat(LogFormat.parse("j9")).isEqualTo(LogFormat.J9);
        assertThat(LogFormat.parse("GRAAL")).isEqualTo(LogFormat.GRAAL);
    }

    @Test
    void test_unknown_key_is_rejected() {
        assertThatThrownBy(() -> LogFormat.parse("zing"))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessage("Unknown log format: 'zing'. Known formats: hotspot, j9, graal");
        assertThatThrownBy(() -> LogFormat.parse("j9x"))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("Known formats: hotspot, j9, graal");
    }

    @ParameterizedTest
    @EnumSource(LogFormat.class)
    void display_name_matches_expected_value(LogFormat format) {
        assertThat(format.displayName()).isNotBlank();
    }

    @ParameterizedTest
    @MethodSource("logFormats")
    void display_name_returns_expected_value(LogFormat format, String expected) {
        assertThat(format.displayName()).isEqualTo(expected);
    }

    @Test
    void from_key_returns_null_for_unknown_key() {
        assertThat(LogFormat.fromKey("test")).isNull();
    }

    @Test
    void from_key_returns_null_for_null_key() {
        assertThat(LogFormat.fromKey(null)).isNull();
    }

    @Test
    void from_key_returns_format_for_known_key() {
        assertThat(LogFormat.fromKey("hotspot")).isEqualTo(LogFormat.HOTSPOT);
        assertThat(LogFormat.fromKey("HOTSPOT")).isEqualTo(LogFormat.HOTSPOT);
    }

    @ParameterizedTest
    @ValueSource(strings = {"zing", "j9x"})
    void unknown_key_is_rejected(String key) {
        assertThatThrownBy(() -> LogFormat.parse(key))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("Known formats: hotspot, j9, graal");
    }
}

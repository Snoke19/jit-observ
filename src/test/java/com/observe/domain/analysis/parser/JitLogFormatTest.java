package com.observe.domain.analysis.parser;

import com.observe.domain.jitlog.parser.JitLogFormat;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JitLogFormatTest {

    private static Stream<Arguments> logFormats() {
        return Stream.of(
            Arguments.of(JitLogFormat.HOTSPOT, "HotSpot LogCompilation"),
            Arguments.of(JitLogFormat.J9, "IBM J9 verbose GC / JIT log"),
            Arguments.of(JitLogFormat.GRAAL, "GraalVM compiler log")
        );
    }

    @Test
    void test_null_and_blank_mean_omitted() {
        assertThat(JitLogFormat.parse(null)).isNull();
        assertThat(JitLogFormat.parse("")).isNull();
        assertThat(JitLogFormat.parse("   ")).isNull();
    }

    @Test
    void test_known_keys_are_matched_case_insensitively() {
        assertThat(JitLogFormat.parse("hotspot")).isEqualTo(JitLogFormat.HOTSPOT);
        assertThat(JitLogFormat.parse("HOTSPOT")).isEqualTo(JitLogFormat.HOTSPOT);
        assertThat(JitLogFormat.parse("j9")).isEqualTo(JitLogFormat.J9);
        assertThat(JitLogFormat.parse("GRAAL")).isEqualTo(JitLogFormat.GRAAL);
    }

    @Test
    void test_unknown_key_is_rejected() {
        assertThatThrownBy(() -> JitLogFormat.parse("zing"))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessage("Unknown log format: 'zing'. Known formats: hotspot, j9, graal");
        assertThatThrownBy(() -> JitLogFormat.parse("j9x"))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("Known formats: hotspot, j9, graal");
    }

    @ParameterizedTest
    @EnumSource(JitLogFormat.class)
    void display_name_matches_expected_value(JitLogFormat format) {
        assertThat(format.displayName()).isNotBlank();
    }

    @ParameterizedTest
    @MethodSource("logFormats")
    void display_name_returns_expected_value(JitLogFormat format, String expected) {
        assertThat(format.displayName()).isEqualTo(expected);
    }

    @Test
    void from_key_returns_null_for_unknown_key() {
        assertThat(JitLogFormat.fromKey("test")).isNull();
    }

    @Test
    void from_key_returns_null_for_null_key() {
        assertThat(JitLogFormat.fromKey(null)).isNull();
    }

    @Test
    void from_key_returns_format_for_known_key() {
        assertThat(JitLogFormat.fromKey("hotspot")).isEqualTo(JitLogFormat.HOTSPOT);
        assertThat(JitLogFormat.fromKey("HOTSPOT")).isEqualTo(JitLogFormat.HOTSPOT);
    }

    @ParameterizedTest
    @ValueSource(strings = {"zing", "j9x"})
    void unknown_key_is_rejected(String key) {
        assertThatThrownBy(() -> JitLogFormat.parse(key))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("Known formats: hotspot, j9, graal");
    }
}

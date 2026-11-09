package com.observe.analysis.parser;

import com.observe.domain.analysis.parser.LogFormat;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("LogFormat.parse")
class LogFormatTest {

    @Test
    @DisplayName("null and blank mean omitted")
    void test_null_and_blank_mean_omitted() {
        assertThat(LogFormat.parse(null)).isNull();
        assertThat(LogFormat.parse("")).isNull();
        assertThat(LogFormat.parse("   ")).isNull();
    }

    @Test
    @DisplayName("known keys are matched case-insensitively")
    void test_known_keys_are_matched_case_insensitively() {
        assertThat(LogFormat.parse("hotspot")).isEqualTo(LogFormat.HOTSPOT);
        assertThat(LogFormat.parse("HOTSPOT")).isEqualTo(LogFormat.HOTSPOT);
        assertThat(LogFormat.parse("j9")).isEqualTo(LogFormat.J9);
        assertThat(LogFormat.parse("GRAAL")).isEqualTo(LogFormat.GRAAL);
    }

    @Test
    @DisplayName("an unknown key is rejected with the known keys listed")
    void test_unknown_key_is_rejected() {
        assertThatThrownBy(() -> LogFormat.parse("zing"))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessage("Unknown log format: 'zing'. Known formats: hotspot, j9, graal");
        assertThatThrownBy(() -> LogFormat.parse("j9x"))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("Known formats: hotspot, j9, graal");
    }
}

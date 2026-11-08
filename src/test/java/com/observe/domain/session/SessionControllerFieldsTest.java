package com.observe.domain.session;

import com.observe.domain.analysis.parser.LogFormat;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("SessionController multipart configuration fields")
class SessionControllerFieldsTest {

    @Test
    @DisplayName("no field means null: the configuration record applies its defaults")
    void test_absent_field_means_null() {
        assertThat(SessionController.locationList(null)).isNull();
        assertThat(SessionController.locationList(List.of())).isNull();
        assertThat(SessionController.includeJdkSources(null)).isNull();
        assertThat(SessionController.includeJdkSources("  ")).isNull();
    }

    @Test
    @DisplayName("repeated fields and comma-separated values are both accepted")
    void test_repeated_and_comma_separated_values() {
        assertThat(SessionController.locationList(List.of("a", "b")))
            .containsExactly("a", "b");
        assertThat(SessionController.locationList(List.of("a,b,c")))
            .containsExactly("a", "b", "c");
        assertThat(SessionController.locationList(List.of(" a , b ", "c")))
            .containsExactly("a", "b", "c");
    }

    @Test
    @DisplayName("blank entries are dropped; an all-blank list means no locations")
    void test_blank_entries_are_dropped() {
        assertThat(SessionController.locationList(List.of(" , "))).isNull();
        assertThat(SessionController.locationList(List.of("a,,b"))).containsExactly("a", "b");
    }

    @Test
    @DisplayName("includeJdkSources parses true/false case-insensitively and rejects anything else")
    void test_include_jdk_sources_parsing() {
        assertThat(SessionController.includeJdkSources("true")).isTrue();
        assertThat(SessionController.includeJdkSources("TRUE")).isTrue();
        assertThat(SessionController.includeJdkSources("false")).isFalse();

        assertThatThrownBy(() -> SessionController.includeJdkSources("maybe"))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("includeJdkSources")
            .hasMessageContaining("expected 'true' or 'false'");
    }

    @Test
    @DisplayName("logFormat omission means null (the record applies its default)")
    void test_log_format_omission_means_null() {
        assertThat(SessionController.logFormat(null)).isNull();
        assertThat(SessionController.logFormat("  ")).isNull();
    }

    @Test
    @DisplayName("logFormat accepts known keys case-insensitively")
    void test_log_format_known_keys() {
        assertThat(SessionController.logFormat("hotspot")).isEqualTo(LogFormat.HOTSPOT);
        assertThat(SessionController.logFormat("HOTSPOT")).isEqualTo(LogFormat.HOTSPOT);
        assertThat(SessionController.logFormat("j9")).isEqualTo(LogFormat.J9);
        assertThat(SessionController.logFormat("graal")).isEqualTo(LogFormat.GRAAL);
    }

    @Test
    @DisplayName("an unknown logFormat key is rejected with the known keys listed")
    void test_log_format_unknown_key_is_rejected() {
        assertThatThrownBy(() -> SessionController.logFormat("zing"))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("Invalid 'logFormat' form field: 'zing'")
            .hasMessageContaining("Known formats: hotspot, j9, graal");
    }
}

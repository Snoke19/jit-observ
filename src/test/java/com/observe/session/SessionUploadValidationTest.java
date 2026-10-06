package com.observe.session;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("upload filename rules")
class SessionUploadValidationTest {

    @Test
    void test_plain_filename_passes_through() {
        assertThat(SessionController.normalizeUploadFilename("hotspot.log")).isEqualTo("hotspot.log");
    }

    @Test
    void test_missing_or_blank_filename_becomes_null() {
        assertThat(SessionController.normalizeUploadFilename(null)).isNull();
        assertThat(SessionController.normalizeUploadFilename("")).isNull();
        assertThat(SessionController.normalizeUploadFilename("   ")).isNull();
    }

    @Test
    void test_filename_at_max_length_is_accepted() {
        String name = "a".repeat(SessionController.MAX_UPLOAD_FILENAME_LENGTH);

        assertThat(SessionController.normalizeUploadFilename(name)).isEqualTo(name);
    }

    @Test
    void test_overlong_filename_is_rejected() {
        assertThatThrownBy(() -> SessionController.normalizeUploadFilename(
            "a".repeat(SessionController.MAX_UPLOAD_FILENAME_LENGTH + 1)))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("at most 255 characters");
    }

    @Test
    void test_parse_reason_swaps_temp_path_for_filename() {
        assertThat(SessionService.sanitizedParseReason(
            "Failed to parse C:\\Temp\\jit-observ-123.log",
            java.nio.file.Path.of("C:\\Temp\\jit-observ-123.log"),
            "hotspot.log"))
            .isEqualTo("Failed to parse hotspot.log");
    }

    @Test
    void test_parse_reason_without_detail_falls_back() {
        assertThat(SessionService.sanitizedParseReason(null, null, null))
            .isEqualTo("Log could not be parsed");
        assertThat(SessionService.sanitizedParseReason("   ", null, "x.log"))
            .isEqualTo("Log could not be parsed");
    }

    @Test
    void test_parse_reason_without_temp_path_is_unchanged() {
        assertThat(SessionService.sanitizedParseReason("plain failure", null, "x.log"))
            .isEqualTo("plain failure");
    }
}

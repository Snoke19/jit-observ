package com.observe.shared;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class RequestValidationTest {

    @Test
    void validateFilenameRejectsControlCharacters() {
        for (char control : new char[]{'\n', '\r', '\t', '\u0000', '\u007f', '\u0085'}) {
            assertThatThrownBy(() -> RequestValidation.validateFilename("bad" + control + "name.log"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("control characters");
        }
    }

    @Test
    void validateFilenameRejectsOverlongFilename() {
        assertThatThrownBy(() -> RequestValidation.validateFilename("a".repeat(256)))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("at most 255 characters");
    }

    @Test
    void validateFilenamePreservesOrdinaryFilename() {
        assertThat(RequestValidation.validateFilename("hotspot.log")).isEqualTo("hotspot.log");
    }

    @Test
    void validateIdRejectsNonCanonicalUuid() {
        assertThatThrownBy(() -> RequestValidation.validateId("1-1-1-1-1"))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessage("id has wrong format");
    }

    @Test
    void validateIdPreservesNullAndMalformedInputErrors() {
        assertThatThrownBy(() -> RequestValidation.validateId(null))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessage("id must not be blank");
        assertThatThrownBy(() -> RequestValidation.validateId("not-a-uuid"))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessage("id has wrong format");
    }

    @Test
    void validateIdAcceptsCanonicalUuidCaseInsensitively() {
        String id = "550E8400-E29B-41D4-A716-446655440000";

        assertThat(RequestValidation.validateId(id)).isEqualTo("550e8400-e29b-41d4-a716-446655440000");
    }
}

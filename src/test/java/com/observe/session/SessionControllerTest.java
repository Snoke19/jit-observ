package com.observe.session;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SessionControllerTest {

    @Test
    void validateFilenameRejectsControlCharacters() {
        for (char control : new char[]{'\n', '\r', '\t', '\u0000', '\u007f', '\u0085'}) {
            assertThatThrownBy(() -> SessionController.validateFilename("bad" + control + "name.log"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("control characters");
        }
    }

    @Test
    void validateFilenamePreservesOrdinaryFilename() {
        assertThat(SessionController.validateFilename("hotspot.log")).isEqualTo("hotspot.log");
    }
}

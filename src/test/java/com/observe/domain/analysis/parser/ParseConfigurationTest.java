package com.observe.domain.analysis.parser;

import com.observe.domain.analysis.parser.configuration.ParseConfiguration;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ParseConfigurationTest {

    @Test
    void all_fields_are_required() {
        assertThatThrownBy(() -> new ParseConfiguration(null, "/project", "/jdk"))
            .isInstanceOf(NullPointerException.class)
            .hasMessage("logFormat is required");

        assertThatThrownBy(() -> new ParseConfiguration(LogFormat.HOTSPOT, null, "/jdk"))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessage("projectDirectory is required");

        assertThatThrownBy(() -> new ParseConfiguration(LogFormat.HOTSPOT, "   ", "/jdk"))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessage("projectDirectory is required");

        assertThatThrownBy(() -> new ParseConfiguration(LogFormat.HOTSPOT, "/project", null))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessage("jdkHome is required");

        assertThatThrownBy(() -> new ParseConfiguration(LogFormat.HOTSPOT, "/project", "   "))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessage("jdkHome is required");
    }

    @Test
    void valid_configuration_is_accepted() {
        assertThatCode(() -> new ParseConfiguration(LogFormat.HOTSPOT, "/project", "/jdk"))
            .doesNotThrowAnyException();
    }
}
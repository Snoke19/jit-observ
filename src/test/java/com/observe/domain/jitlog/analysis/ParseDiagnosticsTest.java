package com.observe.domain.jitlog.analysis;

import com.observe.infrastructure.jitlog.extract.info.records.ParseDiagnostics;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

public class ParseDiagnosticsTest {

    @Test
    void test_parse_diagnostics() {
        List<String> errors = new ArrayList<>(List.of("error"));
        List<String> parserWarnings = new ArrayList<>(List.of("parser warning"));
        List<String> messages = new ArrayList<>(List.of("message"));
        ParseDiagnostics diagnostics = new ParseDiagnostics(errors, parserWarnings, messages);
        errors.add("later error");
        parserWarnings.add("later warning");
        messages.add("later message");

        assertThat(diagnostics.parseErrors()).containsExactly("error");
        assertThat(diagnostics.warnings()).containsExactly("parser warning");
        assertThat(diagnostics.messages()).containsExactly("message");
        assertThatThrownBy(() -> diagnostics.parseErrors().add("other")).isInstanceOf(UnsupportedOperationException.class);
        assertThatThrownBy(() -> diagnostics.warnings().add("other")).isInstanceOf(UnsupportedOperationException.class);
        assertThatThrownBy(() -> diagnostics.messages().add("other")).isInstanceOf(UnsupportedOperationException.class);
    }
}

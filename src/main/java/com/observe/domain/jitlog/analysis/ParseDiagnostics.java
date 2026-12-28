package com.observe.domain.jitlog.analysis;

import java.util.List;
import java.util.Objects;

public record ParseDiagnostics(List<String> parseErrors,
                               List<String> warnings,
                               List<String> messages) {

    public ParseDiagnostics {
        parseErrors = List.copyOf(Objects.requireNonNull(parseErrors, "parseErrors"));
        warnings = List.copyOf(Objects.requireNonNull(warnings, "warnings"));
        messages = List.copyOf(Objects.requireNonNull(messages, "messages"));
    }
}

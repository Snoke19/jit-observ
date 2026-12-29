package com.observe.infrastructure.jitlog.extract.info.records;

import java.util.List;
import java.util.Objects;

public record ParseDiagnostics(List<String> parseErrors, List<String> warnings, List<String> messages) {

    public ParseDiagnostics {
        Objects.requireNonNull(parseErrors, "parseErrors");
        Objects.requireNonNull(warnings, "warnings");
        Objects.requireNonNull(messages, "messages");
    }
}

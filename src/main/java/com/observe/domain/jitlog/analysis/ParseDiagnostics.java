package com.observe.domain.jitlog.analysis;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

/**
 * Diagnostics recorded while parsing. Collections are defensively copied and
 * unmodifiable.
 */
public record ParseDiagnostics(List<String> parseErrors,
                               List<String> warnings,
                               List<String> messages) {

    public ParseDiagnostics {
        parseErrors = Collections.unmodifiableList(new ArrayList<>(Objects.requireNonNull(parseErrors, "parseErrors")));
        warnings = Collections.unmodifiableList(new ArrayList<>(Objects.requireNonNull(warnings, "warnings")));
        messages = Collections.unmodifiableList(new ArrayList<>(Objects.requireNonNull(messages, "messages")));
    }
}

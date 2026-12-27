package com.observe.domain.jitlog.analysis;

import java.util.*;

/**
 * Server-side class locations configured for the parse and the warnings
 * produced while resolving them. Collections are defensively copied and
 * unmodifiable.
 */
public record ClasspathInfo(Set<String> classLocations, List<String> warnings) {

    public ClasspathInfo {
        classLocations = Collections.unmodifiableSet(new LinkedHashSet<>(Objects.requireNonNull(classLocations, "classLocations")));
        warnings = Collections.unmodifiableList(new ArrayList<>(Objects.requireNonNull(warnings, "warnings")));
    }
}

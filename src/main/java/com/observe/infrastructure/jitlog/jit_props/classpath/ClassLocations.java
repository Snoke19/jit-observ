package com.observe.infrastructure.jitlog.jit_props.classpath;

import java.util.*;

public record ClassLocations(Set<String> classLocations, List<String> warnings) {

    public ClassLocations {
        classLocations = Collections.unmodifiableSet(new LinkedHashSet<>(Objects.requireNonNull(classLocations, "classLocations")));
        warnings = List.copyOf(Objects.requireNonNull(warnings, "warnings"));
    }
}

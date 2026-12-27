package com.observe.domain.jitlog.analysis;

import java.util.*;

public record ClasspathInfo(Set<String> classLocations, List<String> warnings) {

    public ClasspathInfo {
        classLocations = Collections.unmodifiableSet(new LinkedHashSet<>(Objects.requireNonNull(classLocations, "classLocations")));
        warnings = Collections.unmodifiableList(new ArrayList<>(Objects.requireNonNull(warnings, "warnings")));
    }
}

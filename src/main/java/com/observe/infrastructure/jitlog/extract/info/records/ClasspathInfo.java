package com.observe.infrastructure.jitlog.extract.info.records;

import java.util.List;
import java.util.Objects;
import java.util.Set;

public record ClasspathInfo(Set<String> classLocations, List<String> warnings) {

    public ClasspathInfo {
        Objects.requireNonNull(classLocations, "classLocations");
        Objects.requireNonNull(warnings, "warnings");
    }
}

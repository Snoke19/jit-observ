package com.observe.domain.compiled_methods.model;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

public record UncommonTrapInfo(Integer bci, Map<String, String> attributes) {

    public UncommonTrapInfo(Integer bci, Map<String, String> attributes) {
        this.bci = bci;
        this.attributes = attributes == null ? Collections.emptyMap() : Collections.unmodifiableMap(new LinkedHashMap<>(attributes));
    }
}

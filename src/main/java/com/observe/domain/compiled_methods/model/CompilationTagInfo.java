package com.observe.domain.compiled_methods.model;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

public record CompilationTagInfo(String tagName, Map<String, String> attributes) {

    public CompilationTagInfo(String tagName, Map<String, String> attributes) {
        this.tagName = tagName;
        this.attributes = attributes == null
            ? Map.of()
            : Collections.unmodifiableMap(new LinkedHashMap<>(attributes));
    }
}

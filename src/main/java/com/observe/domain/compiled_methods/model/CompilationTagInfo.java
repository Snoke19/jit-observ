package com.observe.domain.compiled_methods.model;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public record CompilationTagInfo(String tagName,
                                 Map<String, String> attributes,
                                 List<CompilationTagInfo> children) {

    public CompilationTagInfo {
        attributes = attributes == null ? Map.of() : Collections.unmodifiableMap(new LinkedHashMap<>(attributes));
        children = children == null ? List.of() : List.copyOf(children);
    }
}

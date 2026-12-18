package com.observe.domain.compiled_methods.model;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.util.List;

public final class CompiledMethodJson {

    private static final TypeReference<List<CompilationEntry>> COMPILATIONS = new TypeReference<>() {
    };

    private static final ObjectMapper MAPPER = JsonMapper.builder()
        .disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
        .enable(DeserializationFeature.READ_UNKNOWN_ENUM_VALUES_AS_NULL)
        .build();

    private CompiledMethodJson() {
    }

    public static String writeCompilations(List<CompilationEntry> entries) {
        try {
            return MAPPER.writeValueAsString(entries == null ? List.of() : entries);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Failed to serialize compiled method compilations", e);
        }
    }

    public static List<CompilationEntry> readCompilations(String json) {
        if (json == null || json.isBlank()) {
            return List.of();
        }
        try {
            List<CompilationEntry> entries = MAPPER.readValue(json, COMPILATIONS);
            return entries == null ? List.of() : entries;
        } catch (IOException e) {
            throw new IllegalStateException("Failed to deserialize compiled method compilations", e);
        }
    }
}

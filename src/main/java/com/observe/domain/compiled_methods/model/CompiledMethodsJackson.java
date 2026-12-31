package com.observe.domain.compiled_methods.model;

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.json.JsonMapper;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import java.io.IOException;

@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class CompiledMethodsJackson {

    private static final ObjectMapper MAPPER = JsonMapper.builder()
        .disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
        .enable(DeserializationFeature.READ_UNKNOWN_ENUM_VALUES_AS_NULL)
        .build();

    static String writeJson(Object value) throws JsonProcessingException {
        return MAPPER.writeValueAsString(value);
    }

    static CompilationEntry readJsonCompilationEntry(String json) throws IOException {
        return MAPPER.readValue(json, CompilationEntry.class);
    }

    static <T> T readJson(String json, TypeReference<T> type) throws IOException {
        return MAPPER.readValue(json, type);
    }

    static JsonParser createParser(String json) throws IOException {
        return MAPPER.createParser(json);
    }

    public static String writeStringArray(String[] values) throws JsonProcessingException {
        return MAPPER.writeValueAsString(values);
    }

    public static String[] readStringArray(String json) throws JsonProcessingException {
        return MAPPER.readValue(json, String[].class);
    }
}

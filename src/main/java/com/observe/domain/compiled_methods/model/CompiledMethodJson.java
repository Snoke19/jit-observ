package com.observe.domain.compiled_methods.model;

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.JsonToken;
import com.fasterxml.jackson.core.type.TypeReference;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class CompiledMethodJson {

    private static final TypeReference<List<CompilationEntry>> COMPILATIONS = new TypeReference<>() {
    };

    public static String writeCompilations(List<CompilationEntry> entries) {
        try {
            return CompiledMethodsJackson.writeJson(entries == null ? List.of() : entries);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Failed to serialize compiled method compilations", e);
        }
    }

    public static CompilationEntry readLastEmittedCompilation(String json) {
        if (json == null || json.isBlank()) {
            return null;
        }

        List<Long> entryOffsets = new ArrayList<>();
        try (JsonParser parser = CompiledMethodsJackson.createParser(json)) {
            if (parser.nextToken() != JsonToken.START_ARRAY) {
                return null;
            }
            JsonToken token;
            while ((token = parser.nextToken()) != JsonToken.END_ARRAY) {
                if (token == null) {
                    throw new IllegalStateException("Failed to deserialize compiled method compilations");
                }
                if (token == JsonToken.START_OBJECT) {
                    entryOffsets.add(parser.currentTokenLocation().getCharOffset());
                }
                parser.skipChildren();
            }
        } catch (IOException e) {
            throw new IllegalStateException("Failed to deserialize compiled method compilations", e);
        }

        for (int i = entryOffsets.size() - 1; i >= 0; i--) {
            CompilationEntry entry = readEntryAt(json, entryOffsets.get(i));
            if (entry.getNmethod() != null) {
                return entry;
            }
        }
        return null;
    }

    private static CompilationEntry readEntryAt(String json, long offset) {
        try {
            return CompiledMethodsJackson.readJsonCompilationEntry(json.substring((int) offset));
        } catch (IOException e) {
            throw new IllegalStateException("Failed to deserialize compiled method compilations", e);
        }
    }

    public static List<CompilationEntry> readCompilations(String json) {
        if (json == null || json.isBlank()) {
            return List.of();
        }
        try {
            List<CompilationEntry> entries = CompiledMethodsJackson.readJson(json, COMPILATIONS);
            return entries == null ? List.of() : entries;
        } catch (IOException e) {
            throw new IllegalStateException("Failed to deserialize compiled method compilations", e);
        }
    }
}

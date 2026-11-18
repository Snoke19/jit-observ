package com.observe.domain.analysis.model.methods;

import lombok.Getter;

import java.util.Locale;

@Getter
public enum CompilationKind {

    NORMAL("Normal"),
    OSR("OSR"),
    C2N("Native wrapper"),
    C2I("Interpreter adapter"),
    AOT("AOT"),
    AOT_PRELOAD("AOT preload"),
    CONTINUATION_NATIVE("Continuation native"),
    UNKNOWN("Unknown");

    private final String label;

    CompilationKind(String label) {
        this.label = label;
    }

    public static CompilationKind from(String value) {
        if (value == null || value.isBlank()) {
            return NORMAL;
        }

        return switch (value.toLowerCase(Locale.ROOT)) {
            case "osr" -> OSR;
            case "c2n" -> C2N;
            case "c2i" -> C2I;
            case "a" -> AOT;
            case "ap" -> AOT_PRELOAD;
            case "cnt" -> CONTINUATION_NATIVE;
            default -> UNKNOWN;
        };
    }
}

package com.observe.domain.analysis.model.methods;

import lombok.Getter;

import java.util.Locale;

@Getter
public enum CompilationKind {

    /**
     * Standard method compilation.
     * The method is compiled as a whole and can be entered through its regular entry point.
     * Used when no specific compilation kind is provided in the LogCompilation data.
     */
    NORMAL("Normal"),

    /**
     * On-Stack Replacement (OSR) compilation.
     * Compiles a method specifically to allow an already-running interpreted method
     * to transition to compiled code while it is executing, typically inside a loop.
     * The OSR entry point is associated with a specific bytecode index (BCI).
     */
    OSR("OSR"),

    /**
     * C2-to-Native compilation.
     * Creates a native wrapper that allows Java code to invoke a native method
     * through the compiled-code calling convention.
     */
    C2N("Native wrapper"),

    /**
     * C2-to-Interpreter compilation.
     * Creates an adapter that allows compiled code to transfer execution
     * to the interpreter using the expected interpreter calling convention.
     */
    C2I("Interpreter adapter"),

    /**
     * Ahead-of-Time (AOT) compilation.
     * Represents code compiled ahead of application execution rather than
     * being compiled dynamically by the JIT compiler during runtime.
     */
    AOT("AOT"),

    /**
     * Ahead-of-Time preload compilation.
     * Represents an AOT-related compilation entry associated with
     * preloading code before it is needed during normal execution.
     */
    AOT_PRELOAD("AOT preload"),

    /**
     * Continuation-native compilation.
     * Represents native code associated with JVM continuation support,
     * which enables execution to be suspended and resumed.
     */
    CONTINUATION_NATIVE("Continuation native"),

    /**
     * Compilation kind not recognized by this application.
     * Used when the LogCompilation data contains an unsupported or unknown value.
     */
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

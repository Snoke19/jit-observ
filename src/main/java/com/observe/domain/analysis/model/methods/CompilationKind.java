package com.observe.domain.analysis.model.methods;

import lombok.Getter;
import lombok.extern.slf4j.Slf4j;

import java.util.Locale;

@Slf4j
@Getter
public enum CompilationKind {

    /**
     * Unloaded compilation.
     * Represents a compiled method that is no longer loaded in the code cache,
     * typically because the underlying Java method has been garbage collected
     * or the code has been invalidated.
     */
    UNLOADED("Unloaded"),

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

    public static CompilationKind from(String compilationKind) {
        if (compilationKind == null || compilationKind.isBlank()) {
            return null;
        }

        String normalized = compilationKind.trim().toLowerCase(Locale.ROOT);

        return switch (normalized) {
            case "unloaded" -> UNLOADED;
            case "osr" -> OSR;
            case "c2n" -> C2N;
            case "c2i" -> C2I;
            case "a" -> AOT;
            case "ap" -> AOT_PRELOAD;
            case "cnt" -> CONTINUATION_NATIVE;
            default -> {
                log.warn("Unknown compilation kind: '{}'", compilationKind);
                yield UNKNOWN;
            }
        };
    }
}

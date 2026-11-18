package com.observe.domain.analysis.model.methods;

public enum Level {
    LEVEL_0, // For C2N wrappers / Interpreter
    LEVEL_1, // C1 (no profiling)
    LEVEL_2, // C1 (light profiling)
    LEVEL_3, // C1 (full profiling)
    LEVEL_4  // C2
}

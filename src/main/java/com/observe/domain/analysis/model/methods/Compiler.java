package com.observe.domain.analysis.model.methods;

public enum Compiler {
    C1, C2, STALE_TASK;

    public static Compiler classify(String compilerName, boolean emitted, boolean staleTask) {
        if (!emitted) {
            return staleTask ? STALE_TASK : null;
        }

        if ("c1".equalsIgnoreCase(compilerName)) return C1;
        if ("c2".equalsIgnoreCase(compilerName)) return C2;
        return null;
    }
}

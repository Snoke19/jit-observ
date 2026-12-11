package com.observe.domain.analysis.model.methods;

/**
 * JIT compiler tier that produced (or attempted) the compilation.
 * <p>Staleness is reported separately via {@code CompilationEntry.stale} — it is a
 * task status, not a compiler tier.
 */
public enum Compiler {
    C1, C2;

    /**
     * Classify a HotSpot compiler name ({@code compiler='c1'|'c2'} on the {@code <task>} or {@code <nmethod>}).
     * Returns {@code null} for unknown tiers (e.g. Graal / {@code jvmci}).
     */
    public static Compiler classify(String compilerName) {
        if (compilerName == null || compilerName.isBlank()) {
            return null;
        }

        String normalized = compilerName.trim();

        if ("c1".equalsIgnoreCase(normalized)) return C1;
        if ("c2".equalsIgnoreCase(normalized)) return C2;
        return null;
    }
}

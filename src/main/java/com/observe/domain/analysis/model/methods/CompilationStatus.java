package com.observe.domain.analysis.model.methods;

public enum CompilationStatus {
    QUEUED,
    COMPILING,
    EMITTED,
    FAILED,
    UNKNOWN;

    public static CompilationStatus classify(boolean failed,
                                             boolean emitted,
                                             boolean finished,
                                             boolean started,
                                             boolean queued) {
        if (failed) return FAILED;
        if (emitted) return EMITTED;
        if (finished) return UNKNOWN;
        if (started) return COMPILING;
        if (queued) return QUEUED;
        return null;
    }
}

package com.observe.domain.analysis.report.deoptimization;

import com.observe.domain.compiled_methods.model.CompilationKind;
import com.observe.domain.compiled_methods.model.Compiler;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Immutable runtime deoptimization/invalidation event extracted from a
 * top-level HotSpot LogCompilation tag. Compilation-time uncommon-trap
 * metadata remains separate in {@code UncommonTrapInfo}.
 */
public record DeoptimizationInfo(
    Type type,
    Double timestampMillis,
    String compileId,
    Compiler compiler,
    CompilationKind compilationKind,
    String method,
    Integer bci,
    String reason,
    String action,
    String debugId,
    Map<String, String> attributes
) {

    public DeoptimizationInfo {
        attributes = attributes == null
            ? Collections.emptyMap()
            : Collections.unmodifiableMap(new LinkedHashMap<>(attributes));
    }

    public enum Type {
        UNCOMMON_TRAP,
        MAKE_NOT_ENTRANT,
        DEPENDENCY_FAILED
    }
}

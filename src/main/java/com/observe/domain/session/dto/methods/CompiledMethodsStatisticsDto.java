package com.observe.domain.session.dto.methods;

import com.observe.domain.compiled_methods.model.CompilationKind;
import com.observe.domain.compiled_methods.model.Compiler;
import com.observe.domain.compiled_methods.model.Level;
import lombok.Builder;
import lombok.Data;

import java.util.Map;

@Data
@Builder
public class CompiledMethodsStatisticsDto {

    private long compiledMemberCount;
    private int compilationCount;
    private long emittedCount;
    private long failedCount;
    private long staleCount;

    private Map<Compiler, Long> compilersCount;
    private Map<CompilationKind, Long> compilationKindsCount;
    private Map<Level, Long> levelsCount;

    private long nativeBytesKnown;
}

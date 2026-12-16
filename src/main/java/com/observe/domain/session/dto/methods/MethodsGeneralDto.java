package com.observe.domain.session.dto.methods;

import com.observe.domain.analysis.model.methods.CompilationKind;
import com.observe.domain.analysis.model.methods.Compiler;
import com.observe.domain.analysis.model.methods.Level;
import lombok.Builder;
import lombok.Data;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@Data
@Builder
public class MethodsGeneralDto {

    private int compiledMemberCount;
    private int compilationCount;
    private int emittedCount;
    private int failedCount;
    private int staleCount;

    private Map<Compiler, Long> compilersCount;
    private Map<CompilationKind, Long> compilationKindsCount;
    private Map<Level, Long> levelsCount;

    private long nativeBytesKnown;

    @Builder.Default
    private final List<MethodDto> methods = new ArrayList<>();
}

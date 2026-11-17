package com.observe.domain.session.dto;

import lombok.Builder;
import lombok.Data;

import java.util.Map;

@Data
@Builder
public class MethodDto {

    private String methodName;
    private String signature;

    private Compiler lastCompiler;
    private CompilationKind lastCompilationKind;
    private Level lastLevel;

    private CompilationStatus lastCompilationStatus;
    private String lastCompileId;
    private String lastFailureReason;

    private Long iicount;
    private Integer nativeSize;

    private int totalCompiles;
    private Map<Compiler, Integer> compilerCounts;

    private Double queuedSeconds;
    private Double compileStartSeconds;
    private Double methodEmitSeconds;
}

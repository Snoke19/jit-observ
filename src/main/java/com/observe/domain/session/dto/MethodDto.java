package com.observe.domain.session.dto;

import com.observe.domain.analysis.model.methods.CompilationKind;
import com.observe.domain.analysis.model.methods.Compiler;
import com.observe.domain.analysis.model.methods.Level;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class MethodDto {

    private String methodId;
    private String compileId;

    private String methodName;
    private String signature;
    private String returnTypeName;
    private String[] paramTypeNames;

    private Compiler lastCompiler;
    private CompilationKind lastCompilationKind;
    private Level lastLevel;

    private boolean stale;

    private Long iicount;
    private Integer nativeSize;

    private int totalCompiles;
    private List<CompilerCompilationCount> compilerCounts;

    private Double queuedSeconds;
    private Double compileStartSeconds;
    private Double methodEmitSeconds;

    public record CompilerCompilationCount(
        Compiler compiler,
        CompilationKind compilationKind
    ) {
    }
}
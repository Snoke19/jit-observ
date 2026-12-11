package com.observe.domain.session.dto.methods;

import com.observe.domain.analysis.model.methods.CompilationKind;
import com.observe.domain.analysis.model.methods.Compiler;
import com.observe.domain.analysis.model.methods.Level;
import lombok.*;

import java.util.List;

@Data
@SuperBuilder
@NoArgsConstructor
@ToString(callSuper = true)
@EqualsAndHashCode(callSuper = true)
public class MethodDto extends AbstractMethodDto {

    private String compileId;

    private Compiler lastCompiler;
    private CompilationKind lastCompilationKind;
    private Level lastLevel;

    private Boolean stale;

    private Long iicount;
    private Long nativeSize;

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
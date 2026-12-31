package com.observe.domain.session.dto.methods;

import com.observe.domain.compiled_methods.model.CompilationKind;
import com.observe.domain.compiled_methods.model.Compiler;
import com.observe.domain.compiled_methods.model.Level;
import lombok.*;

import java.util.List;

@Data
@SuperBuilder
@NoArgsConstructor
@ToString(callSuper = true)
@EqualsAndHashCode(callSuper = true)
public class CompiledMethodDto extends AbstractMethodDto {

    private String compileId;

    private Compiler lastCompiler;
    private CompilationKind lastCompilationKind;
    private Level lastLevel;

    private Boolean stale;

    private Long iicount;
    private Long nativeSize;

    private int totalCompiles;

    @Builder.Default
    private List<CompilerCompilationCount> compilerCounts = List.of();

    private Double queuedMillis;
    private Double compileStartMillis;
    private Double methodEmitMillis;

    public record CompilerCompilationCount(
        Compiler compiler,
        CompilationKind compilationKind
    ) {
    }
}
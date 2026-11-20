package com.observe.domain.analysis.model.methods;

import com.observe.domain.session.dto.MethodDto;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

/**
 * One method that JITWatch knows about, with its identity, its verifiable
 * bytecode state and every compilation recorded for it. The {@code last*}
 * accessors read the final compilation, so the report can show the method's
 * current state without reshaping the list.
 *
 * <p>Plain report data — built by {@code CompiledMethodsExtractor}, never from
 * a JITWatch type. {@code compilations} is getter-only; add to it through
 * {@link #addCompilation(CompilationEntry)}.</p>
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CompiledMethodInfo {

    private String memberSignature;
    private String classSignature;
    private String memberName;
    private String returnTypeName;
    private String[] paramTypeNames;
    private boolean constructor;
    private boolean compiled;
    private boolean hasClassBytecode;
    private int emittedCount;
    private boolean missingClassDefinition;

    @Builder.Default
    private final List<CompilationEntry> compilations = new ArrayList<>();

    public boolean isEmitted() {
        return emittedCount > 0;
    }

    public void addCompilation(CompilationEntry entry) {
        if (entry == null) return;

        compilations.add(entry);

        if (entry.isEmitted()) {
            emittedCount++;
        }
    }

    public Compiler getLastCompiler() {
        CompilationEntry last = lastCompilation();
        return last == null ? null : last.getCompiler();
    }

    public CompilationKind getLastCompilationKind() {
        CompilationEntry last = lastCompilation();
        return last != null ? last.getCompilationKind() : null;
    }

    public CompilationStatus getLastCompilationStatus() {
        CompilationEntry last = lastCompilation();
        return last != null ? last.getStatus() : null;
    }

    public String getLastCompileId() {
        CompilationEntry last = lastCompilation();
        return last != null ? last.getCompileId() : null;
    }

    public CompilationEntry lastCompilation() {
        return compilations.isEmpty() ? null : compilations.get(compilations.size() - 1);
    }

    public Level getLastLevel() {
        CompilationEntry last = lastCompilation();
        Integer level = last != null ? last.getLevel() : null;

        if (level == null || level < 0 || level >= Level.values().length) return null;

        return Level.values()[level];
    }

    public Long getLastiicount() {
        CompilationEntry last = lastCompilation();
        return last != null ? last.getIicount() : null;
    }

    public List<MethodDto.CompilerCompilationCount> getCompilerCounts() {
        return compilations.stream()
            .map(entry -> new MethodDto.CompilerCompilationCount(
                entry.getCompiler(),
                entry.getCompilationKind()))
            .collect(Collectors.toList());
    }

    public int getCompilerCountsSum() {
        return compilations.size();
    }

    public Integer getLastNativeSize() {
        CompilationEntry last = lastCompilation();
        return last != null ? last.getNativeSize() : null;
    }

    public Double getLastQueuedSeconds() {
        CompilationEntry last = lastCompilation();
        return last != null ? last.getQueuedSeconds() : null;
    }

    public Double getLastCompileStartSeconds() {
        CompilationEntry last = lastCompilation();
        return last != null ? last.getStartSeconds() : null;
    }

    public Double getLastCompileEmitSeconds() {
        CompilationEntry last = lastCompilation();
        return last != null ? last.getEmitSeconds() : null;
    }
}

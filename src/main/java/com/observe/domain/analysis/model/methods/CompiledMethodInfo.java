package com.observe.domain.analysis.model.methods;

import com.observe.domain.session.dto.MethodDto;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.*;
import java.util.stream.Collectors;
import java.util.stream.Stream;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CompiledMethodInfo {

    private UUID methodId;

    private String classSignature;
    private String memberName;
    private String returnTypeName;
    private String[] paramTypeNames;

    private int emittedCount;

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

    private static double latestObservedSeconds(CompilationEntry entry) {
        return Stream.of(
                entry.getQueuedSeconds(),
                entry.getStartSeconds(),
                entry.getEmitSeconds())
            .filter(Objects::nonNull)
            .mapToDouble(Double::doubleValue)
            .max()
            .orElse(Double.NEGATIVE_INFINITY);
    }

    public boolean getLastStale() {
        CompilationEntry last = lastCompilation();
        return last != null && last.isStale();
    }

    public CompilationKind getLastCompilationKind() {
        CompilationEntry last = lastCompilation();
        return last == null ? null : last.getCompilationKind();
    }

    public String getLastCompileId() {
        CompilationEntry last = lastCompilation();
        return last == null ? null : last.getCompileId();
    }

    public CompilationEntry lastCompilation() {
        if (compilations == null || compilations.isEmpty()) {
            return null;
        }

        return compilations.stream()
            .filter(Objects::nonNull)
            .max(Comparator.comparingDouble(CompiledMethodInfo::latestObservedSeconds).thenComparingInt(compilations::indexOf))
            .orElse(null);
    }

    public Level getLastLevel() {
        CompilationEntry last = lastCompilation();
        return last == null ? null : last.getLevel();
    }

    public Long getLastiicount() {
        CompilationEntry last = lastCompilation();
        return last == null ? null : last.getIicount();
    }

    public List<MethodDto.CompilerCompilationCount> getCompilerCounts() {
        return compilations.stream()
            .filter(Objects::nonNull)
            .map(entry -> new MethodDto.CompilerCompilationCount(
                entry.getCompiler(),
                entry.getCompilationKind()))
            .collect(Collectors.toList());
    }

    public int getCompilerCountsSum() {
        return compilations == null ? 0 : compilations.size();
    }

    public Integer getLastNativeSize() {
        CompilationEntry last = lastCompilation();
        return last == null ? null : last.getNativeSize();
    }

    public Double getLastQueuedSeconds() {
        CompilationEntry last = lastCompilation();
        return last == null ? null : last.getQueuedSeconds();
    }

    public Double getLastCompileStartSeconds() {
        CompilationEntry last = lastCompilation();
        return last == null ? null : last.getStartSeconds();
    }

    public Double getLastCompileEmitSeconds() {
        CompilationEntry last = lastCompilation();
        return last == null ? null : last.getEmitSeconds();
    }
}

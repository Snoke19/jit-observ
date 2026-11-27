package com.observe.domain.analysis.model.methods;

import com.observe.domain.session.dto.MethodDto;
import lombok.*;

import java.util.*;
import java.util.stream.Collectors;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CompiledMethodInfo {

    @NonNull
    @Builder.Default
    private final UUID methodId = UUID.randomUUID();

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

    private static double latestObservedSeconds(CompilationEntry entry) {
        Double timestamp = entry.getLastEventAtSeconds();
        return timestamp == null ? Double.NEGATIVE_INFINITY : timestamp;
    }

    private static Double stamp(CompilationEntry.TagData tag) {
        return tag == null ? null : tag.getStampSeconds();
    }

    public Compiler getLastCompiler() {
        CompilationEntry last = lastCompilation();
        return last == null ? null : last.getCompiler();
    }

    public boolean getLastStale() {
        CompilationEntry last = lastCompilation();
        return last != null && last.isStale();
    }

    public CompilationEntry lastCompilation() {
        if (compilations == null || compilations.isEmpty()) return null;

        return compilations.stream()
            .filter(Objects::nonNull)
            .max(Comparator
                .comparingDouble(CompiledMethodInfo::latestObservedSeconds)
                .thenComparingInt(compilations::indexOf))
            .orElse(null);
    }

    public CompilationKind getLastCompilationKind() {
        CompilationEntry last = lastCompilation();
        return last == null ? null : last.getCompilationKind();
    }

    public String getLastCompileId() {
        CompilationEntry last = lastCompilation();
        return last == null ? null : last.getCompileId();
    }

    public Level getLastLevel() {
        CompilationEntry last = lastCompilation();
        return last == null ? null : last.getLevel();
    }

    public Long getLastiicount() {
        CompilationEntry last = lastCompilation();
        return last == null ? null : last.getIicount();
    }

    public String getLastFailureReason() {
        CompilationEntry last = lastCompilation();
        return last == null ? null : last.getFailureReason();
    }

    public int getCompilerCountsSum() {
        return compilations == null ? 0 : compilations.size();
    }

    public List<MethodDto.CompilerCompilationCount> getCompilerCounts() {
        if (compilations == null) return List.of();

        return compilations.stream()
            .filter(Objects::nonNull)
            .map(entry -> new MethodDto.CompilerCompilationCount(
                entry.getCompiler(),
                entry.getCompilationKind()))
            .collect(Collectors.toList());
    }

    public Long getLastNativeSize() {
        CompilationEntry last = lastCompilation();
        return last == null ? null : last.getNativeSize();
    }

    public Double getLastQueuedSeconds() {
        CompilationEntry last = lastCompilation();
        return stamp(last == null ? null : last.getTags() == null
            ? null
            : last.getTags().getTaskQueued());
    }

    public Double getLastCompileStartSeconds() {
        CompilationEntry last = lastCompilation();
        return stamp(last == null ? null : last.getTags() == null
            ? null
            : last.getTags().getTask());
    }

    public Double getLastCompileEmitSeconds() {
        CompilationEntry last = lastCompilation();
        return stamp(last == null ? null : last.getTags() == null
            ? null
            : last.getTags().getNmethod());
    }
}
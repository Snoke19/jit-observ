package com.observe.domain.analysis.model.methods;

import com.observe.domain.session.dto.MethodDto;
import lombok.*;

import java.util.*;
import java.util.stream.Collectors;

@Getter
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

    private String modifiers;
    private boolean constructor;

    private Integer bytecodeSizeBytes;
    private Integer bytecodeInstructionCount;
    private Integer exceptionHandlerCount;
    private Integer lineTableEntryCount;
    private Integer firstSourceLine;
    private Integer lastSourceLine;

    private int emittedCount;

    @Getter(AccessLevel.NONE)
    @Builder.Default
    private final List<CompilationEntry> compilations = new ArrayList<>();

    public List<CompilationEntry> getCompilations() {
        return Collections.unmodifiableList(compilations);
    }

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

    public boolean getLastStale() {
        CompilationEntry last = lastCompilation();
        return last != null && last.isStale();
    }

    public CompilationEntry lastCompilation() {
        if (compilations.isEmpty()) return null;

        for (int i = compilations.size() - 1; i >= 0; i--) {
            CompilationEntry entry = compilations.get(i);
            if (entry != null) return entry;
        }
        return null;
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
        return compilations.size();
    }

    public List<MethodDto.CompilerCompilationCount> getCompilerCounts() {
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
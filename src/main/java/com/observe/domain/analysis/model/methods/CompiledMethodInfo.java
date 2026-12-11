package com.observe.domain.analysis.model.methods;

import com.observe.domain.session.dto.MethodDto;
import lombok.*;

import java.util.*;
import java.util.function.Function;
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

    public CompilationEntry lastCompilation() {
        if (compilations.isEmpty()) return null;

        for (int i = compilations.size() - 1; i >= 0; i--) {
            CompilationEntry entry = compilations.get(i);
            if (entry != null) return entry;
        }
        return null;
    }

    public int getCompilerCountsSum() {
        return compilations.size();
    }

    public Compiler getLastNmethodCompiler() {
        return mapLast(CompilationEntry::getNmethodCompiler);
    }

    public Boolean getLastStale() {
        CompilationEntry last = lastCompilation();
        return last != null && last.isStale();
    }

    public CompilationKind getLastCompilationKind() {
        return mapLast(CompilationEntry::getNmethodCompilationKind);
    }

    public String getLastCompileId() {
        return mapLast(CompilationEntry::getCompileId);
    }

    public Level getLastLevel() {
        return mapLast(CompilationEntry::getLevel);
    }

    public Long getLastiicount() {
        return mapLast(CompilationEntry::getQueuedIicount);
    }

    public String getLastFailureReason() {
        return mapLast(CompilationEntry::getFailureReason);
    }

    public Long getLastNativeSize() {
        return mapLast(CompilationEntry::getNativeSize);
    }

    public Double getLastQueuedSeconds() {
        return mapLast(CompilationEntry::getQueuedSeconds);
    }

    public Double getLastCompileStartSeconds() {
        return mapLast(CompilationEntry::getStartSeconds);
    }

    public Double getLastCompileEmitSeconds() {
        return mapLast(CompilationEntry::getEmitSeconds);
    }

    public List<MethodDto.CompilerCompilationCount> getCompilerCounts() {
        return compilations.stream()
            .filter(Objects::nonNull)
            .map(entry -> new MethodDto.CompilerCompilationCount(
                entry.getNmethodCompiler(),
                entry.getNmethodCompilationKind()))
            .collect(Collectors.toList());
    }

    /**
     * Applies {@code mapper} to the last compilation entry, or returns {@code null}
     * if there isn't one. Centralizes the null-check that every "last*" getter below needs.
     */
    private <T> T mapLast(Function<CompilationEntry, T> mapper) {
        CompilationEntry last = lastCompilation();
        return last == null ? null : mapper.apply(last);
    }
}
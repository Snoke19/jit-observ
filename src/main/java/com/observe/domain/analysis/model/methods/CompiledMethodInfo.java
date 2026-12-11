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
        return mapLast(data -> data.getNmethod() != null ? data.getNmethod().getCompiler() : null);
    }

    public Boolean getLastStale() {
        CompilationEntry last = lastCompilation();
        return last != null && last.getTask() != null && last.getTask().isStale();
    }

    public CompilationKind getLastCompilationKind() {
        return mapLast(data -> data.getNmethod() != null ? data.getNmethod().getCompilationKind() : null);
    }

    public String getLastCompileId() {
        return mapLast(CompilationEntry::getCompileId);
    }

    public Level getLastLevel() {
        return mapLast(CompilationEntry::getLevel);
    }

    public Long getLastiicount() {
        return mapLast(data -> data.getQueued() != null ? data.getQueued().getIicount() : null);
    }

    public String getLastFailureReason() {
        return mapLast(data -> data.getTask() != null ? data.getTask().getFailureReason() : null);
    }

    public Long getLastNativeSize() {
        return mapLast(data -> data.getTaskDone() != null ? data.getTaskDone().getNativeSize() : null);
    }

    public Double getLastQueuedSeconds() {
        return mapLast(data -> data.getQueued() != null ? data.getQueued().getStampSeconds() : null);
    }

    public Double getLastCompileStartSeconds() {
        return mapLast(data -> data.getTask() != null ? data.getTask().getStampSeconds() : null);
    }

    public Double getLastCompileEmitSeconds() {
        return mapLast(data -> data.getNmethod() != null ? data.getNmethod().getStampSeconds() : null);
    }

    public List<MethodDto.CompilerCompilationCount> getCompilerCounts() {
        return compilations.stream()
            .filter(Objects::nonNull)
            .map(entry -> new MethodDto.CompilerCompilationCount(
                entry.getNmethod() != null ? entry.getNmethod().getCompiler() : null,
                entry.getNmethod() != null ? entry.getNmethod().getCompilationKind() : null))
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
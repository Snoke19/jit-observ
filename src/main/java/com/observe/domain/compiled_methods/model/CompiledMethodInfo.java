package com.observe.domain.compiled_methods.model;

import lombok.*;

import java.time.Instant;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CompiledMethodInfo {

    @NonNull
    @Builder.Default
    private final UUID methodId = UUID.randomUUID();

    private UUID sessionId;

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

    private Instant createdAt;

    @Getter(AccessLevel.NONE)
    @Builder.Default
    private final List<CompilationEntry> compilations = new ArrayList<>();

    public List<CompilationEntry> getCompilations() {
        return Collections.unmodifiableList(compilations);
    }

    public boolean isEmitted() {
        return compilations != null && !compilations.isEmpty();
    }

    public Integer getEmittedCount() {
        return compilations != null && !compilations.isEmpty() ? compilations.size() : null;
    }

    private static CompilerCompilationCount toCompilerCompilationCount(CompilationEntry entry) {
        CompilationEntry.NmethodInfo nmethod = entry.getNmethod();
        return new CompilerCompilationCount(
            nmethod != null ? nmethod.getCompiler() : null,
            nmethod != null ? nmethod.getCompilationKind() : null);
    }

    public void addCompilation(CompilationEntry entry) {
        if (entry == null) return;

        compilations.add(entry);
    }

    public int getCompilerCountsSum() {
        return compilations.size();
    }

    public String getLastCompileId() {
        return mapLast(CompilationEntry::getCompileId);
    }

    public Level getLastLevel() {
        return mapLast(CompilationEntry::getLevel);
    }

    /**
     * The most recent non-null compilation entry, or {@code null} if there are none.
     * Compilations are assumed to be recorded in chronological order.
     */
    public CompilationEntry lastCompilation() {
        for (int i = compilations.size() - 1; i >= 0; i--) {
            CompilationEntry entry = compilations.get(i);
            if (entry != null) {
                return entry;
            }
        }
        return null;
    }

    public Compiler getLastNmethodCompiler() {
        return mapLast(CompilationEntry::getNmethod, CompilationEntry.NmethodInfo::getCompiler);
    }

    public CompilationKind getLastCompilationKind() {
        return mapLast(CompilationEntry::getNmethod, CompilationEntry.NmethodInfo::getCompilationKind);
    }

    public Double getLastCompileEmitSeconds() {
        return mapLast(CompilationEntry::getNmethod, CompilationEntry.NmethodInfo::getStampSeconds);
    }

    public Long getLastNativeSize() {
        return mapLast(CompilationEntry::getTaskDone, CompilationEntry.TaskDoneInfo::getNativeSize);
    }

    public Boolean getLastStale() {
        return Boolean.TRUE.equals(mapLast(CompilationEntry::getTask, CompilationEntry.TaskInfo::isStale));
    }

    public String getLastFailureReason() {
        return mapLast(CompilationEntry::getTask, CompilationEntry.TaskInfo::getFailureReason);
    }

    public Double getLastCompileStartSeconds() {
        return mapLast(CompilationEntry::getTask, CompilationEntry.TaskInfo::getStampSeconds);
    }

    public Long getLastiicount() {
        return mapLast(CompilationEntry::getQueued, CompilationEntry.QueuedInfo::getIicount);
    }

    public Double getLastQueuedSeconds() {
        return mapLast(CompilationEntry::getQueued, CompilationEntry.QueuedInfo::getStampSeconds);
    }

    public List<CompilerCompilationCount> getCompilerCounts() {
        return compilations.stream()
            .filter(Objects::nonNull)
            .map(CompiledMethodInfo::toCompilerCompilationCount)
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

    /**
     * Two-step variant of {@link #mapLast(Function)}: extracts an intermediate value
     * (e.g. the last entry's nmethod/task/queued sub-record) and, only if that's
     * present, applies {@code mapper} to it. Avoids repeating the same
     * "is the intermediate null?" check in every accessor above.
     */
    private <A, T> T mapLast(Function<CompilationEntry, A> extractor, Function<A, T> mapper) {
        A value = mapLast(extractor);
        return value == null ? null : mapper.apply(value);
    }
}
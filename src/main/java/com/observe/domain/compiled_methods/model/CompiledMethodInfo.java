package com.observe.domain.compiled_methods.model;

import com.fasterxml.jackson.annotation.JsonIgnore;
import lombok.*;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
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

    @Builder.Default
    private String compilations = "[]";

    @JsonIgnore
    public List<CompilationEntry> getCompilationEntries() {
        return List.copyOf(CompiledMethodJson.readCompilations(compilations));
    }

    public boolean isEmitted() {
        return entries().stream().anyMatch(entry -> entry != null && entry.isEmitted());
    }

    public Integer getEmittedCount() {
        List<CompilationEntry> entries = entries();
        return entries.isEmpty()
            ? null
            : (int) entries.stream().filter(entry -> entry != null && entry.isEmitted()).count();
    }

    private List<CompilationEntry> entries() {
        return CompiledMethodJson.readCompilations(compilations);
    }

    private static CompilerCompilationCount toCompilerCompilationCount(CompilationEntry entry) {
        CompilationEntry.NmethodInfo nmethod = entry.getNmethod();
        return new CompilerCompilationCount(
            nmethod != null ? nmethod.getCompiler() : null,
            nmethod != null ? nmethod.getCompilationKind() : null);
    }

    public void addCompilation(CompilationEntry entry) {
        if (entry == null) return;

        List<CompilationEntry> updated = new ArrayList<>(entries());
        updated.add(entry);
        compilations = CompiledMethodJson.writeCompilations(updated);
    }

    public int getCompilerCountsSum() {
        return entries().size();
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
        List<CompilationEntry> compilations = entries();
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

    public Double getLastCompileEmitMillis() {
        return mapLast(CompilationEntry::getNmethod, CompilationEntry.NmethodInfo::getStampMillis);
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

    public Double getLastCompileStartMillis() {
        return mapLast(CompilationEntry::getTask, CompilationEntry.TaskInfo::getStampMillis);
    }

    public Long getLastiicount() {
        return mapLast(CompilationEntry::getQueued, CompilationEntry.QueuedInfo::getIicount);
    }

    public Double getLastQueuedMillis() {
        return mapLast(CompilationEntry::getQueued, CompilationEntry.QueuedInfo::getStampMillis);
    }

    public List<CompilerCompilationCount> getCompilerCounts() {
        return entries().stream()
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
package com.observe.domain.analysis.model.methods;

import com.fasterxml.jackson.annotation.JsonIgnore;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.util.Map;
import java.util.function.Function;

import static com.chrisnewland.jitwatch.core.JITWatchConstants.S_REASON_STALE_TASK;

@Getter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CompilationEntry {

    private String compileId;

    private QueuedInfo queued;
    private TaskInfo task;
    private TaskDoneInfo taskDone;
    private NmethodInfo nmethod;

    @Getter
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class QueuedInfo {
        private Map<String, String> attributes;
        private Double stampSeconds;
        private Level level;
        private Long iicount;
        private Compiler compiler;
    }

    @Getter
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class TaskInfo {
        private Map<String, String> attributes;
        private Double stampSeconds;
        private Compiler compiler;
        private Level level;
        private CompilationKind compilationKind;
        private Long iicount;
        private String failureReason;
    }

    @Getter
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class TaskDoneInfo {
        private Map<String, String> attributes;
        private Boolean success;
        private Long nativeSize;
    }

    @Getter
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class NmethodInfo {
        private Map<String, String> attributes;
        private Double stampSeconds;
        private Compiler compiler;
        private Level level;
        private CompilationKind compilationKind;
    }

    @JsonIgnore
    public Compiler getNmethodCompiler() {
        return from(nmethod, NmethodInfo::getCompiler);
    }

    @JsonIgnore
    public CompilationKind getNmethodCompilationKind() {
        return from(nmethod, NmethodInfo::getCompilationKind);
    }

    @JsonIgnore
    public Level getLevel() {
        if (nmethod != null) return levelFrom(nmethod.getLevel(), nmethod.getCompiler());
        if (queued != null) return levelFrom(queued.getLevel(), queued.getCompiler());
        return null;
    }

    private static Level levelFrom(Level explicitLevel, Compiler compiler) {
        if (explicitLevel != null) return explicitLevel;
        return Compiler.C2.equals(compiler) ? Level.LEVEL_4 : null;
    }

    @JsonIgnore
    public Long getQueuedIicount() {
        return from(queued, QueuedInfo::getIicount);
    }

    @JsonIgnore
    public Long getTaskIicount() {
        return from(task, TaskInfo::getIicount);
    }

    @JsonIgnore
    public Long getNativeSize() {
        return from(taskDone, TaskDoneInfo::getNativeSize);
    }

    @JsonIgnore
    public boolean isOsr() {
        return CompilationKind.OSR.equals(getNmethodCompilationKind());
    }

    @JsonIgnore
    public boolean isC2n() {
        return CompilationKind.C2N.equals(getNmethodCompilationKind());
    }

    @JsonIgnore
    public boolean isEmitted() {
        return nmethod != null;
    }

    @JsonIgnore
    public boolean isFinished() {
        return taskDone != null;
    }

    @JsonIgnore
    public String getFailureReason() {
        return from(task, TaskInfo::getFailureReason);
    }

    @JsonIgnore
    public boolean isStale() {
        return S_REASON_STALE_TASK.equals(getFailureReason());
    }

    @JsonIgnore
    public Boolean isTaskFailed() {
        return taskDone != null && Boolean.FALSE.equals(taskDone.getSuccess());
    }

    @JsonIgnore
    public Double getQueuedSeconds() {
        return from(queued, QueuedInfo::getStampSeconds);
    }

    @JsonIgnore
    public Double getStartSeconds() {
        return from(task, TaskInfo::getStampSeconds);
    }

    @JsonIgnore
    public Double getEmitSeconds() {
        return from(nmethod, NmethodInfo::getStampSeconds);
    }

    private static <S, T> T from(S stage, Function<S, T> extractor) {
        return stage != null ? extractor.apply(stage) : null;
    }
}
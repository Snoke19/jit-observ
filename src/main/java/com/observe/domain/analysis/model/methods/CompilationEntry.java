package com.observe.domain.analysis.model.methods;

import com.fasterxml.jackson.annotation.JsonIgnore;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.util.Map;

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
    public Compiler getCompiler() {
        return nmethod == null ? null : nmethod.getCompiler();
    }

    @JsonIgnore
    public CompilationKind getCompilationKind() {
        return nmethod == null ? null : nmethod.getCompilationKind();
    }

    @JsonIgnore
    public Level getLevel() {
        if (nmethod != null && nmethod.getLevel() != null) return nmethod.getLevel();
        if (queued != null && queued.getLevel() != null) return queued.getLevel();

        return Compiler.C2.equals(getCompiler()) ? Level.LEVEL_4 : null;
    }

    @JsonIgnore
    public Long getIicount() {
        return task != null ? task.getIicount() : null;
    }

    @JsonIgnore
    public Long getNativeSize() {
        return taskDone == null ? null : taskDone.getNativeSize();
    }

    @JsonIgnore
    public boolean isOsr() {
        return CompilationKind.OSR.equals(getCompilationKind());
    }

    @JsonIgnore
    public boolean isC2n() {
        return CompilationKind.C2N.equals(getCompilationKind());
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
        return task == null ? null : task.getFailureReason();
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
        return queued == null ? null : queued.getStampSeconds();
    }

    @JsonIgnore
    public Double getStartSeconds() {
        return task == null ? null : task.getStampSeconds();
    }

    @JsonIgnore
    public Double getEmitSeconds() {
        return nmethod == null ? null : nmethod.getStampSeconds();
    }
}
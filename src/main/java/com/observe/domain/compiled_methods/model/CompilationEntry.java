package com.observe.domain.compiled_methods.model;

import com.fasterxml.jackson.annotation.JsonIgnore;
import lombok.*;

import java.util.List;
import java.util.Map;

import static com.chrisnewland.jitwatch.core.JITWatchConstants.S_REASON_STALE_TASK;

@Data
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
        private Double stampMillis;
        private Level level;
        private Long iicount;
        private Compiler compiler;

        @Builder.Default
        private List<CompilationTagInfo> additionalTags = List.of();

        public List<CompilationTagInfo> getAdditionalTags() {
            return additionalTags == null ? List.of() : additionalTags;
        }
    }

    @Getter
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class TaskInfo {
        private Map<String, String> attributes;
        private Double stampMillis;
        private Compiler compiler;
        private Level level;
        private CompilationKind compilationKind;
        private Long iicount;
        private String failureReason;
        private List<UncommonTrapInfo> uncommonTraps;

        @Builder.Default
        private List<CompilationTagInfo> additionalTags = List.of();

        public List<CompilationTagInfo> getAdditionalTags() {
            return additionalTags == null ? List.of() : additionalTags;
        }

        public List<UncommonTrapInfo> getUncommonTraps() {
            return uncommonTraps == null ? List.of() : uncommonTraps;
        }

        @JsonIgnore
        public boolean isStale() {
            return S_REASON_STALE_TASK.equals(getFailureReason());
        }
    }

    @Getter
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class TaskDoneInfo {
        private Map<String, String> attributes;
        private Double stampMillis;
        private Boolean success;
        private Long nativeSize;

        @Builder.Default
        private List<CompilationTagInfo> additionalTags = List.of();

        public List<CompilationTagInfo> getAdditionalTags() {
            return additionalTags == null ? List.of() : additionalTags;
        }

        @JsonIgnore
        public Boolean isTaskFailed() {
            return Boolean.FALSE.equals(getSuccess());
        }
    }

    @Getter
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class NmethodInfo {
        private Map<String, String> attributes;
        private Double stampMillis;
        private Compiler compiler;
        private Level level;
        private CompilationKind compilationKind;

        @Builder.Default
        private List<CompilationTagInfo> additionalTags = List.of();

        public List<CompilationTagInfo> getAdditionalTags() {
            return additionalTags == null ? List.of() : additionalTags;
        }

        @JsonIgnore
        public boolean isC2n() {
            return CompilationKind.C2N.equals(getCompilationKind());
        }

        @JsonIgnore
        public boolean isOsr() {
            return CompilationKind.OSR.equals(getCompilationKind());
        }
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
    public boolean isEmitted() {
        return nmethod != null;
    }

    @JsonIgnore
    public boolean isFinished() {
        return taskDone != null;
    }
}
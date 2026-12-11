package com.observe.domain.session.dto.methods;

import com.observe.domain.analysis.model.methods.CompilationKind;
import com.observe.domain.analysis.model.methods.Compiler;
import com.observe.domain.analysis.model.methods.Level;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.Map;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CompilationTimelineEntryDto {

    private String compileId;
    private String failureReason;
    private boolean taskFailed;
    private boolean stale;
    private boolean emitted;

    private QueuedInfoDto queued;
    private TaskInfoDto task;
    private TaskDoneInfoDto taskDone;
    private NmethodInfoDto nmethod;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class QueuedInfoDto {
        private Map<String, String> attributes;
        private Double stampSeconds;
        private Level level;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class TaskInfoDto {
        private Map<String, String> attributes;
        private Double stampSeconds;
        private Compiler compiler;
        private Level level;
        private CompilationKind compilationKind;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class TaskDoneInfoDto {
        private Map<String, String> attributes;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class NmethodInfoDto {
        private Map<String, String> attributes;
        private Double stampSeconds;
        private Compiler compiler;
        private Level level;
        private CompilationKind compilationKind;
    }
}

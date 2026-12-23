package com.observe.domain.session.dto.methods;

import com.observe.domain.compiled_methods.model.CompilationKind;
import com.observe.domain.compiled_methods.model.Compiler;
import com.observe.domain.compiled_methods.model.Level;
import com.observe.domain.compiled_methods.model.UncommonTrapInfo;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;
import java.util.Map;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CompilationTimelineEntryDto {

    private String compileId;
    private String failureReason;
    private boolean taskFailed;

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
        private Double stampMillis;
        private Level level;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class TaskInfoDto {
        private Map<String, String> attributes;
        private Double stampMillis;
        private Compiler compiler;
        private Level level;
        private CompilationKind compilationKind;
        private List<UncommonTrapInfo> uncommonTraps;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class TaskDoneInfoDto {
        private Map<String, String> attributes;
        private Double stampMillis;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class NmethodInfoDto {
        private Map<String, String> attributes;
        private Double stampMillis;
        private Compiler compiler;
        private Level level;
        private CompilationKind compilationKind;
    }
}

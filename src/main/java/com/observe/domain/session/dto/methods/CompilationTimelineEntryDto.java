package com.observe.domain.session.dto.methods;

import com.observe.domain.compiled_methods.model.*;
import com.observe.domain.compiled_methods.model.Compiler;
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

        @Builder.Default
        private List<CompilationTagInfo> additionalTags = List.of();

        public List<CompilationTagInfo> getAdditionalTags() {
            return additionalTags == null ? List.of() : additionalTags;
        }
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

        @Builder.Default
        private List<CompilationTagInfo> additionalTags = List.of();

        public List<CompilationTagInfo> getAdditionalTags() {
            return additionalTags == null ? List.of() : additionalTags;
        }
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class TaskDoneInfoDto {
        private Map<String, String> attributes;
        private Double stampMillis;

        @Builder.Default
        private List<CompilationTagInfo> additionalTags = List.of();

        public List<CompilationTagInfo> getAdditionalTags() {
            return additionalTags == null ? List.of() : additionalTags;
        }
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

        @Builder.Default
        private List<CompilationTagInfo> additionalTags = List.of();

        public List<CompilationTagInfo> getAdditionalTags() {
            return additionalTags == null ? List.of() : additionalTags;
        }
    }
}

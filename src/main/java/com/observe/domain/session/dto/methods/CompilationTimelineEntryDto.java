package com.observe.domain.session.dto.methods;

import com.observe.domain.compiled_methods.model.*;
import com.observe.domain.compiled_methods.model.Compiler;
import lombok.*;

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
    @SuperBuilder
    @NoArgsConstructor
    public abstract static class TimelineEventInfoDto {
        private Map<String, String> attributes;
        private Double stampMillis;

        @Builder.Default
        private List<CompilationTagInfo> additionalTags = List.of();

        public List<CompilationTagInfo> getAdditionalTags() {
            return additionalTags == null ? List.of() : additionalTags;
        }
    }

    @Data
    @SuperBuilder
    @NoArgsConstructor
    @ToString(callSuper = true)
    @EqualsAndHashCode(callSuper = true)
    public static class QueuedInfoDto extends TimelineEventInfoDto {
        private Level level;
    }

    @Data
    @SuperBuilder
    @NoArgsConstructor
    @ToString(callSuper = true)
    @EqualsAndHashCode(callSuper = true)
    public static class TaskInfoDto extends TimelineEventInfoDto {
        private Compiler compiler;
        private Level level;
        private CompilationKind compilationKind;

        @Builder.Default
        private List<UncommonTrapInfo> uncommonTraps = List.of();
    }

    @Data
    @SuperBuilder
    @NoArgsConstructor
    @ToString(callSuper = true)
    @EqualsAndHashCode(callSuper = true)
    public static class TaskDoneInfoDto extends TimelineEventInfoDto {
    }

    @Data
    @SuperBuilder
    @NoArgsConstructor
    @ToString(callSuper = true)
    @EqualsAndHashCode(callSuper = true)
    public static class NmethodInfoDto extends TimelineEventInfoDto {
        private Compiler compiler;
        private Level level;
        private CompilationKind compilationKind;
    }
}

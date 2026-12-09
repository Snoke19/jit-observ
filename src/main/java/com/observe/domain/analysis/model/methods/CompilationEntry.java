package com.observe.domain.analysis.model.methods;

import lombok.*;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

@Getter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CompilationEntry {

    private static final String FAILURE_TAG = "failure";
    private static final String REASON_ATTRIBUTE = "reason";
    private static final String STALE_TASK_REASON = "stale task";

    private String compileId;
    private Compiler compiler;
    private CompilationKind compilationKind;
    private Level level;

    private Integer osrBci;
    private Long bytes;
    private Long count;
    private Long backEdgeCount;
    private Boolean blocking;

    /**
     * tag: {@code <task_done>}, attribute: success
     * <p>
     * Task result: {@code 1} means the compilation succeeded; {@code 0} means it failed.
     * <p>
     * When a task fails, HotSpot may also emit a {@code <failure reason='...'>}
     * record inside the task; use that reason rather than guessing from the boolean alone.
     */
    private Boolean taskSuccess;

    private Long nativeSize;
    private Long iicount;

    @Builder.Default
    private CompilationTags tags = new CompilationTags();

    public boolean isOsr() {
        return compilationKind == CompilationKind.OSR;
    }

    public boolean isC2n() {
        return compilationKind == CompilationKind.C2N;
    }

    public boolean isEmitted() {
        return tags != null && tags.getNmethod() != null;
    }

    public boolean isFinished() {
        return tags != null && tags.getTaskDone() != null;
    }

    private static Double stampOf(TagData tag) {
        return tag == null ? null : tag.getStampSeconds();
    }

    public String getFailureReason() {
        TagData failure = getFailureTag();
        if (failure == null || failure.getAttributes() == null) {
            return null;
        }

        String reason = failure.getAttributes().get(REASON_ATTRIBUTE);
        return reason == null || reason.isBlank() ? null : reason.trim();
    }

    public Double getQueuedSeconds() {
        return stampOf(tags == null ? null : tags.getTaskQueued());
    }

    public Double getStartSeconds() {
        return stampOf(tags == null ? null : tags.getTask());
    }

    public Double getEmitSeconds() {
        return stampOf(tags == null ? null : tags.getNmethod());
    }

    public boolean isStale() {
        return STALE_TASK_REASON.equals(getFailureReason());
    }

    private TagData getFailureTag() {
        TagData task = tags == null ? null : tags.getTask();
        if (task == null || task.getChildren() == null) return null;

        return task.getChildren().stream()
            .filter(child -> child != null && FAILURE_TAG.equals(child.getTagName()))
            .findFirst()
            .orElse(null);
    }

    @Getter
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class CompilationTags {
        private TagData taskQueued;
        private TagData task;
        private TagData nmethod;
        private TagData taskDone;
    }

    @Getter
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class TagData {

        private String tagName;
        private Double stampSeconds;

        @Getter(AccessLevel.NONE)
        private Map<String, String> attributes;

        @Getter(AccessLevel.NONE)
        @Builder.Default
        private List<TagData> children = new ArrayList<>();

        /**
         * Reconstructed XML from the parsed JITWatch tag, not original log text.
         */
        private String reconstructedXml;

        public Map<String, String> getAttributes() {
            return attributes == null ? Map.of() : Collections.unmodifiableMap(attributes);
        }

        public List<TagData> getChildren() {
            return children == null ? List.of() : Collections.unmodifiableList(children);
        }
    }
}
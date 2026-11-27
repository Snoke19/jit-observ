package com.observe.domain.analysis.model.methods;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@Data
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

    @Builder.Default
    private CompilationTags tags = new CompilationTags();

    private static Double stampOf(TagData tag) {
        return tag == null ? null : tag.getStampSeconds();
    }

    private static Double later(Double current, Double candidate) {
        if (candidate == null) {
            return current;
        }
        if (current == null || candidate > current) {
            return candidate;
        }
        return current;
    }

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

    public Boolean getSuccess() {
        TagData taskDone = tags == null ? null : tags.getTaskDone();
        return taskDone == null ? null : taskDone.getBooleanAttribute("success");
    }

    public Long getNativeSize() {
        TagData taskDone = tags == null ? null : tags.getTaskDone();
        return taskDone == null ? null : taskDone.getLongAttribute("nmsize");
    }

    public Long getIicount() {
        TagData taskQueued = tags == null ? null : tags.getTaskQueued();
        return taskQueued == null ? null : taskQueued.getLongAttribute("iicount");
    }

    public String getFailureReason() {
        TagData failure = getFailureTag();
        if (failure == null || failure.getAttributes() == null) {
            return null;
        }

        String reason = failure.getAttributes().get(REASON_ATTRIBUTE);
        return reason == null || reason.isBlank() ? null : reason.trim();
    }

    public boolean isStale() {
        return STALE_TASK_REASON.equals(getFailureReason());
    }

    public Double getLastEventAtSeconds() {
        if (tags == null) {
            return null;
        }

        Double latest = null;
        latest = later(latest, stampOf(tags.getTaskQueued()));
        latest = later(latest, stampOf(tags.getTask()));
        latest = later(latest, stampOf(tags.getNmethod()));
        latest = later(latest, stampOf(tags.getTaskDone()));
        return latest;
    }

    public boolean isFailed() {
        Boolean success = getSuccess();
        return success != null ? !success : hasFailureTag();
    }

    public boolean hasFailureIndication() {
        return hasFailureTag() || Boolean.FALSE.equals(getSuccess());
    }

    public boolean hasKnownOutcome() {
        return getSuccess() != null || hasFailureTag();
    }

    public boolean hasAnomalousFailureSignal() {
        return hasFailureTag() && Boolean.TRUE.equals(getSuccess());
    }

    public boolean hasFailureTag() {
        return getFailureTag() != null;
    }

    private TagData getFailureTag() {
        TagData task = tags == null ? null : tags.getTask();
        if (task == null || task.getChildren() == null) {
            return null;
        }

        return task.getChildren().stream()
            .filter(child -> child != null && FAILURE_TAG.equals(child.getTagName()))
            .findFirst()
            .orElse(null);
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

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class CompilationTags {
        private TagData taskQueued;
        private TagData task;
        private TagData nmethod;
        private TagData taskDone;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class TagData {

        private String tagName;
        private Double stampSeconds;
        private Map<String, String> attributes;

        @Builder.Default
        private List<TagData> children = new ArrayList<>();

        /**
         * Reconstructed XML from the parsed JITWatch tag, not original log text.
         */
        private String reconstructedXml;

        public Long getLongAttribute(String name) {
            if (attributes == null) {
                return null;
            }

            String value = attributes.get(name);
            if (value == null || value.isBlank()) {
                return null;
            }

            try {
                return Long.valueOf(value.trim());
            } catch (NumberFormatException ignored) {
                return null;
            }
        }

        public Boolean getBooleanAttribute(String name) {
            if (attributes == null) {
                return null;
            }

            String value = attributes.get(name);
            if (value == null) {
                return null;
            }

            if ("1".equals(value) || "true".equalsIgnoreCase(value)) {
                return Boolean.TRUE;
            }
            if ("0".equals(value) || "false".equalsIgnoreCase(value)) {
                return Boolean.FALSE;
            }

            return null;
        }
    }
}
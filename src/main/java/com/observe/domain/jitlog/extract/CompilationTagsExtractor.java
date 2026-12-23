package com.observe.domain.jitlog.extract;

import com.chrisnewland.jitwatch.model.Compilation;
import com.chrisnewland.jitwatch.model.Tag;
import com.chrisnewland.jitwatch.model.Task;
import com.observe.domain.analysis.report.methods.TagValues;
import com.observe.domain.compiled_methods.model.CompilationTagInfo;
import com.observe.domain.compiled_methods.model.UncommonTrapInfo;

import java.util.ArrayList;
import java.util.List;

import static com.chrisnewland.jitwatch.core.JITWatchConstants.ATTR_BCI;
import static com.chrisnewland.jitwatch.core.JITWatchConstants.TAG_UNCOMMON_TRAP;

public final class CompilationTagsExtractor {

    private CompilationTagsExtractor() {
    }

    public static Extraction extract(Compilation compilation) {
        if (compilation == null) {
            return new Extraction(List.of(), List.of(), List.of(), List.of(), List.of());
        }

        Task task = compilation.getTagTask();
        Tag taskDone = compilation.getTagTaskDone();

        return new Extraction(
            childrenOf(compilation.getTagTaskQueued()),
            childrenOf(task),
            childrenOf(taskDone),
            childrenOf(compilation.getTagNMethod()),
            uncommonTraps(task, taskDone)
        );
    }

    private static List<CompilationTagInfo> childrenOf(Tag parent) {
        if (parent == null) {
            return List.of();
        }

        List<CompilationTagInfo> result = new ArrayList<>();
        for (Tag child : parent.getChildren()) {
            if (child != null) {
                result.add(toInfo(child));
            }
        }

        return List.copyOf(result);
    }

    private static CompilationTagInfo toInfo(Tag tag) {
        List<CompilationTagInfo> children = new ArrayList<>();

        for (Tag child : tag.getChildren()) {
            if (child != null) {
                children.add(toInfo(child));
            }
        }

        return new CompilationTagInfo(tag.getName(), tag.getAttributes(), children);
    }

    private static List<UncommonTrapInfo> uncommonTraps(Task task, Tag taskDone) {
        if (task == null) {
            return List.of();
        }

        List<UncommonTrapInfo> result = new ArrayList<>();
        collectUncommonTraps(task, taskDone, result);
        return List.copyOf(result);
    }

    private static void collectUncommonTraps(Tag parent, Tag taskDone, List<UncommonTrapInfo> result) {
        for (Tag child : parent.getChildren()) {
            if (child == null || child == taskDone) {
                continue;
            }

            if (TAG_UNCOMMON_TRAP.equals(child.getName())) {
                result.add(new UncommonTrapInfo(TagValues.intValue(child, ATTR_BCI), child.getAttributes()));
            }

            collectUncommonTraps(child, taskDone, result);
        }
    }

    public record Extraction(List<CompilationTagInfo> queuedTags,
                             List<CompilationTagInfo> taskTags,
                             List<CompilationTagInfo> taskDoneTags,
                             List<CompilationTagInfo> nmethodTags,
                             List<UncommonTrapInfo> uncommonTraps) {
        public Extraction {
            queuedTags = immutable(queuedTags);
            taskTags = immutable(taskTags);
            taskDoneTags = immutable(taskDoneTags);
            nmethodTags = immutable(nmethodTags);
            uncommonTraps = uncommonTraps == null ? List.of() : List.copyOf(uncommonTraps);
        }

        private static List<CompilationTagInfo> immutable(List<CompilationTagInfo> tags) {
            return tags == null ? List.of() : List.copyOf(tags);
        }
    }
}

package com.observe.infrastructure.jitlog.extract.methods;

import com.chrisnewland.jitwatch.model.Compilation;
import com.chrisnewland.jitwatch.model.Tag;
import com.chrisnewland.jitwatch.model.Task;
import com.observe.domain.compiled_methods.model.CompilationTagInfo;
import com.observe.domain.compiled_methods.model.UncommonTrapInfo;
import com.observe.infrastructure.jitlog.extract.TagNumbers;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import java.util.*;

import static com.chrisnewland.jitwatch.core.JITWatchConstants.*;

@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class CompilationTagsExtractor {

    private static final Set<String> LIFECYCLE_TAG_NAMES = Set.of(
        TAG_TASK_QUEUED,
        TAG_TASK,
        TAG_TASK_DONE,
        TAG_NMETHOD
    );

    public static Extraction extract(Compilation compilation) {
        if (compilation == null) return Extraction.empty();

        Task task = compilation.getTagTask();
        Tag queued = compilation.getTagTaskQueued();
        Tag taskDone = compilation.getTagTaskDone();
        Tag nmethod = compilation.getTagNMethod();

        return new Extraction(
            childrenOf(queued),
            childrenOf(task),
            childrenOf(taskDone),
            childrenOf(nmethod),
            uncommonTraps(task, taskDone));
    }

    private static List<CompilationTagInfo> childrenOf(Tag parent) {
        return childrenOf(parent, identitySet());
    }

    private static List<CompilationTagInfo> childrenOf(Tag parent, Set<Tag> path) {
        if (parent == null) return List.of();

        List<CompilationTagInfo> result = new ArrayList<>();
        for (Tag child : children(parent)) {
            if (child == null) continue;
            if (!path.add(child)) {
                throw new IllegalArgumentException("Cyclic compilation tag tree at '" + child.getName() + "'");
            }
            result.add(toInfo(child, path));
            path.remove(child);
        }

        return List.copyOf(result);
    }

    private static CompilationTagInfo toInfo(Tag tag, Set<Tag> path) {
        return new CompilationTagInfo(
            tag.getName(),
            tag.getAttributes(),
            childrenOf(tag, path)
        );
    }

    private static List<UncommonTrapInfo> uncommonTraps(Task task, Tag taskDone) {
        if (task == null || task == taskDone) return List.of();

        List<UncommonTrapInfo> result = new ArrayList<>();
        collectUncommonTraps(task, result);
        return List.copyOf(result);
    }

    private static void collectUncommonTraps(Tag parent, List<UncommonTrapInfo> result) {
        for (Tag child : children(parent)) {
            if (child == null || isLifecycleTag(child)) continue;

            if (TAG_UNCOMMON_TRAP.equals(child.getName())) {
                result.add(new UncommonTrapInfo(TagNumbers.intValue(child, ATTR_BCI), child.getAttributes()));
            }

            collectUncommonTraps(child, result);
        }
    }

    private static boolean isLifecycleTag(Tag tag) {
        String name = tag.getName();
        return name != null && LIFECYCLE_TAG_NAMES.contains(name);
    }

    private static List<Tag> children(Tag tag) {
        if (tag == null) return List.of();

        List<Tag> children = tag.getChildren();
        return children == null ? List.of() : children;
    }

    private static Set<Tag> identitySet() {
        return Collections.newSetFromMap(new IdentityHashMap<>());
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

        private static Extraction empty() {
            return new Extraction(List.of(), List.of(), List.of(), List.of(), List.of());
        }

        private static List<CompilationTagInfo> immutable(List<CompilationTagInfo> tags) {
            return tags == null ? List.of() : List.copyOf(tags);
        }
    }
}

package com.observe.domain.jitlog.extract;

import com.chrisnewland.jitwatch.model.Compilation;
import com.chrisnewland.jitwatch.model.Tag;
import com.chrisnewland.jitwatch.model.Task;
import com.observe.domain.analysis.report.methods.TagValues;
import com.observe.domain.compiled_methods.model.CompilationTagInfo;
import com.observe.domain.compiled_methods.model.UncommonTrapInfo;

import java.util.*;

import static com.chrisnewland.jitwatch.core.JITWatchConstants.*;

public final class CompilationTagsExtractor {

    private static final Set<String> STRUCTURED_TAG_NAMES = Set.of(
        TAG_TASK_QUEUED,
        TAG_TASK,
        TAG_TASK_DONE,
        TAG_NMETHOD
    );

    private CompilationTagsExtractor() {
    }

    public static Extraction extract(Compilation compilation) {
        if (compilation == null) return new Extraction(List.of(), List.of(), List.of(), List.of(), List.of());

        Task task = compilation.getTagTask();
        Tag taskDone = compilation.getTagTaskDone();
        Set<Tag> taskNodes = subtree(task, taskDone);
        Set<Tag> assigned = identitySet();

        // task_done can be both below task and exposed separately by Compilation.
        // Claim it first so no other collection can claim its subtree.
        List<CompilationTagInfo> taskDoneTags = childrenOf(taskDone, taskDone, taskNodes, assigned, false);
        List<CompilationTagInfo> queuedTags = childrenOf(compilation.getTagTaskQueued(), taskDone, taskNodes, assigned, false);
        List<CompilationTagInfo> taskTags = childrenOf(task, taskDone, taskNodes, assigned, true);
        List<CompilationTagInfo> nmethodTags = childrenOf(compilation.getTagNMethod(), taskDone, taskNodes, assigned, false);

        return new Extraction(queuedTags, taskTags, taskDoneTags, nmethodTags, uncommonTraps(task, taskDone));
    }

    private static List<CompilationTagInfo> childrenOf(Tag parent,
                                                       Tag taskDone,
                                                       Set<Tag> taskNodes,
                                                       Set<Tag> assigned,
                                                       boolean taskOwner) {
        if (parent == null || !assigned.add(parent)) return List.of();

        return collectChildren(parent, taskDone, taskNodes, assigned, taskOwner);
    }

    private static List<CompilationTagInfo> collectChildren(Tag parent,
                                                            Tag taskDone,
                                                            Set<Tag> taskNodes,
                                                            Set<Tag> assigned,
                                                            boolean taskOwner) {
        List<CompilationTagInfo> result = new ArrayList<>();

        for (Tag child : children(parent)) {
            if (child == null) {
                continue;
            }

            if (taskOwner && child == taskDone) {
                excludeSubtree(child, assigned);
                continue;
            }

            if (!assigned.add(child)) {
                continue;
            }

            String tagName = child.getName();
            boolean structured = tagName != null && STRUCTURED_TAG_NAMES.contains(tagName);
            boolean representedTrap = taskOwner && taskNodes.contains(child) && TAG_UNCOMMON_TRAP.equals(tagName);

            if (structured || representedTrap) {
                // Dedicated tags own their complete subtrees; never promote descendants.
                excludeSubtree(child, assigned);
                continue;
            }

            result.add(toInfo(child, taskDone, taskNodes, assigned, taskOwner));
        }

        return List.copyOf(result);
    }

    private static CompilationTagInfo toInfo(Tag tag, Tag taskDone, Set<Tag> taskNodes, Set<Tag> assigned, boolean taskOwner) {
        return new CompilationTagInfo(
            tag.getName(),
            tag.getAttributes(),
            collectChildren(tag, taskDone, taskNodes, assigned, taskOwner)
        );
    }

    private static void excludeSubtree(Tag tag, Set<Tag> assigned) {
        assigned.addAll(subtree(tag, null));
    }

    private static Set<Tag> subtree(Tag root, Tag excluded) {
        Set<Tag> nodes = identitySet();
        collectNodes(root, excluded, nodes);
        return nodes;
    }

    private static void collectNodes(Tag tag, Tag excluded, Set<Tag> nodes) {
        if (tag == null || tag == excluded || !nodes.add(tag)) {
            return;
        }

        for (Tag child : children(tag)) {
            collectNodes(child, excluded, nodes);
        }
    }

    private static List<UncommonTrapInfo> uncommonTraps(Task task, Tag taskDone) {
        if (task == null || task == taskDone) return List.of();

        List<UncommonTrapInfo> result = new ArrayList<>();
        Set<Tag> visited = identitySet();
        visited.add(task);
        collectUncommonTraps(task, taskDone, visited, result);

        return List.copyOf(result);
    }

    private static void collectUncommonTraps(Tag parent, Tag taskDone, Set<Tag> visited, List<UncommonTrapInfo> result) {
        for (Tag child : children(parent)) {
            if (child == null || child == taskDone || !visited.add(child)) {
                continue;
            }

            if (TAG_UNCOMMON_TRAP.equals(child.getName())) {
                result.add(new UncommonTrapInfo(TagValues.intValue(child, ATTR_BCI), child.getAttributes()));
            }

            collectUncommonTraps(child, taskDone, visited, result);
        }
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

        private static List<CompilationTagInfo> immutable(List<CompilationTagInfo> tags) {
            return tags == null ? List.of() : List.copyOf(tags);
        }
    }
}

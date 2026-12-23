package com.observe.domain.analysis.report.methods;

import com.chrisnewland.jitwatch.model.Compilation;
import com.chrisnewland.jitwatch.model.Tag;
import com.chrisnewland.jitwatch.model.Task;
import com.observe.domain.compiled_methods.model.CompilationTagInfo;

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
        if (compilation == null) return new Extraction(List.of(), List.of(), List.of(), List.of());

        Task task = compilation.getTagTask();
        Tag taskDone = compilation.getTagTaskDone();
        Set<Tag> taskNodes = subtree(task, taskDone);
        Set<Tag> assigned = identitySet();

        // The parser retains task_done both below task and in this Compilation slot.
        // Claim that subtree first so its descendants have exactly one owner.
        List<CompilationTagInfo> taskDoneTags = new ArrayList<>();
        collectRoot(taskDone, taskNodes, assigned, taskDoneTags);

        List<CompilationTagInfo> queuedTags = new ArrayList<>();
        collectRoot(compilation.getTagTaskQueued(), taskNodes, assigned, queuedTags);

        List<CompilationTagInfo> taskTags = new ArrayList<>();
        collectRoot(task, taskNodes, assigned, taskTags);

        List<CompilationTagInfo> nmethodTags = new ArrayList<>();
        collectRoot(compilation.getTagNMethod(), taskNodes, assigned, nmethodTags);

        return new Extraction(queuedTags, taskTags, taskDoneTags, nmethodTags);
    }

    private static void collectRoot(Tag root, Set<Tag> taskNodes, Set<Tag> assigned, List<CompilationTagInfo> result) {
        if (root == null || !assigned.add(root)) return;

        for (Tag child : children(root)) {
            collect(child, taskNodes, assigned, result);
        }
    }

    private static void collect(Tag tag, Set<Tag> taskNodes, Set<Tag> assigned, List<CompilationTagInfo> result) {
        if (tag == null || !assigned.add(tag)) return;

        String tagName = tag.getName();
        boolean structured = tagName != null && STRUCTURED_TAG_NAMES.contains(tagName);
        boolean representedTrap = taskNodes.contains(tag) && TAG_UNCOMMON_TRAP.equals(tagName);
        if (!structured && !representedTrap) {
            result.add(new CompilationTagInfo(tagName, tag.getAttributes()));
        }

        for (Tag child : children(tag)) {
            collect(child, taskNodes, assigned, result);
        }
    }

    private static Set<Tag> subtree(Tag root, Tag excluded) {
        Set<Tag> nodes = identitySet();
        collectNodes(root, excluded, nodes);
        return nodes;
    }

    private static void collectNodes(Tag tag, Tag excluded, Set<Tag> nodes) {
        if (tag == null || tag == excluded || !nodes.add(tag)) return;

        for (Tag child : children(tag)) {
            collectNodes(child, excluded, nodes);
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
                             List<CompilationTagInfo> nmethodTags) {

        public Extraction(List<CompilationTagInfo> queuedTags,
                          List<CompilationTagInfo> taskTags,
                          List<CompilationTagInfo> taskDoneTags,
                          List<CompilationTagInfo> nmethodTags) {
            this.queuedTags = immutable(queuedTags);
            this.taskTags = immutable(taskTags);
            this.taskDoneTags = immutable(taskDoneTags);
            this.nmethodTags = immutable(nmethodTags);
        }

        private static List<CompilationTagInfo> immutable(List<CompilationTagInfo> tags) {
            return tags == null ? List.of() : List.copyOf(tags);
        }
    }
}

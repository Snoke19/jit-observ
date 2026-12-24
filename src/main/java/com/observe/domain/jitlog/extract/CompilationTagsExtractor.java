package com.observe.domain.jitlog.extract;

import com.chrisnewland.jitwatch.model.Compilation;
import com.chrisnewland.jitwatch.model.Tag;
import com.chrisnewland.jitwatch.model.Task;
import com.observe.domain.analysis.report.methods.TagValues;
import com.observe.domain.compiled_methods.model.CompilationTagInfo;
import com.observe.domain.compiled_methods.model.UncommonTrapInfo;

import java.util.*;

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
        Tag queued = compilation.getTagTaskQueued();
        Tag taskDone = compilation.getTagTaskDone();
        Tag nmethod = compilation.getTagNMethod();

        List<Tag> roots = new ArrayList<>();
        addLifecycleRoot(roots, queued);
        addLifecycleRoot(roots, task);
        addLifecycleRoot(roots, taskDone);
        addLifecycleRoot(roots, nmethod);

        Set<Tag> lifecycleRoots = identitySet();
        for (Tag root : roots) {
            if (!lifecycleRoots.add(root)) {
                throw new IllegalArgumentException("Duplicate lifecycle root in compilation: " + root.getName());
            }
        }

        // Validate identity references independently of the generic hierarchy.
        // Nested dedicated roots are validated through their own root entries.
        Map<Tag, Tag> owners = new IdentityHashMap<>();
        for (Tag root : roots) {
            mapOwnership(root, root, lifecycleRoots, owners, identitySet());
        }

        return new Extraction(
            childrenOf(queued),
            childrenOf(task),
            childrenOf(taskDone),
            childrenOf(nmethod),
            uncommonTraps(task, taskDone, lifecycleRoots));
    }

    private static void addLifecycleRoot(List<Tag> roots, Tag root) {
        if (root != null) roots.add(root);
    }

    private static void mapOwnership(Tag tag,
                                     Tag owner,
                                     Set<Tag> lifecycleRoots,
                                     Map<Tag, Tag> owners,
                                     Set<Tag> path) {
        if (tag == null || (tag != owner && lifecycleRoots.contains(tag))) {
            return;
        }
        if (path.contains(tag)) {
            throw new IllegalArgumentException("Cyclic compilation tag tree at '" + tag.getName() + "'");
        }
        if (owners.containsKey(tag)) {
            if (owners.get(tag) != owner) {
                throw new IllegalArgumentException("Ambiguous ownership for compilation tag '" + tag.getName() + "'");
            }
            throw new IllegalArgumentException("Duplicate compilation tag reference '" + tag.getName() + "'");
        }

        owners.put(tag, owner);
        path.add(tag);
        for (Tag child : children(tag)) {
            mapOwnership(child, owner, lifecycleRoots, owners, path);
        }
        path.remove(tag);
    }

    private static List<CompilationTagInfo> childrenOf(Tag parent) {
        return childrenOf(parent, identitySet());
    }

    private static List<CompilationTagInfo> childrenOf(Tag parent, Set<Tag> path) {
        if (parent == null) return List.of();

        List<CompilationTagInfo> result = new ArrayList<>();
        Set<Tag> seen = identitySet();

        for (Tag child : children(parent)) {
            if (child == null) continue;
            if (!seen.add(child)) {
                throw new IllegalArgumentException("Duplicate compilation tag reference '" + child.getName() + "'");
            }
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

    private static List<UncommonTrapInfo> uncommonTraps(Task task, Tag taskDone, Set<Tag> lifecycleRoots) {
        if (task == null || task == taskDone) return List.of();

        // Task traps are intentionally present in both representations:
        // UncommonTrapInfo for structured access and CompilationTagInfo for XML fidelity.
        List<UncommonTrapInfo> result = new ArrayList<>();
        Set<Tag> visited = identitySet();
        visited.add(task);
        collectUncommonTraps(task, lifecycleRoots, visited, result);

        return List.copyOf(result);
    }

    private static void collectUncommonTraps(Tag parent, Set<Tag> lifecycleRoots, Set<Tag> visited, List<UncommonTrapInfo> result) {
        for (Tag child : children(parent)) {
            if (child == null || lifecycleRoots.contains(child) || !visited.add(child)) {
                continue;
            }

            if (TAG_UNCOMMON_TRAP.equals(child.getName())) {
                result.add(new UncommonTrapInfo(TagValues.intValue(child, ATTR_BCI), child.getAttributes()));
            }

            collectUncommonTraps(child, lifecycleRoots, visited, result);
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

package com.observe.domain.jitlog.extract;

import com.chrisnewland.jitwatch.model.Compilation;
import com.chrisnewland.jitwatch.model.Tag;
import com.chrisnewland.jitwatch.model.Task;
import com.observe.domain.analysis.report.methods.TagValues;
import com.observe.domain.compiled_methods.model.*;
import com.observe.domain.compiled_methods.model.CompilationEntry.NmethodInfo;
import com.observe.domain.compiled_methods.model.CompilationEntry.QueuedInfo;
import com.observe.domain.compiled_methods.model.CompilationEntry.TaskDoneInfo;
import com.observe.domain.compiled_methods.model.CompilationEntry.TaskInfo;
import com.observe.domain.compiled_methods.model.Compiler;

import java.util.*;

import static com.chrisnewland.jitwatch.core.JITWatchConstants.*;

public final class CompilationEntryExtractor {

    private static final String ATTR_SUCCESS = "success";

    private CompilationEntryExtractor() {
    }

    public static CompilationEntry toEntry(Compilation compilation) {
        Tag nmethod = compilation.getTagNMethod();
        Tag queued = compilation.getTagTaskQueued();
        Task task = compilation.getTagTask();
        Tag taskDone = compilation.getTagTaskDone();
        CompilationTagsExtractor.Extraction tags = CompilationTagsExtractor.extract(compilation);

        return CompilationEntry.builder()
            .compileId(compilation.getCompileID())
            .queued(toQueuedInfo(queued, tags.queuedTags()))
            .task(toTaskInfo(task, tags.taskTags(), tags.uncommonTraps()))
            .taskDone(toTaskDoneInfo(taskDone, tags.taskDoneTags()))
            .nmethod(toNmethodInfo(nmethod, tags.nmethodTags()))
            .build();
    }

    private static QueuedInfo toQueuedInfo(Tag taskQueued, List<CompilationTagInfo> additionalTags) {
        if (taskQueued == null) return null;

        return QueuedInfo.builder()
            .attributes(copyOf(taskQueued.getAttributes()))
            .stampMillis(TagValues.stampMillis(taskQueued))
            .compiler(compiler(taskQueued))
            .level(level(taskQueued))
            .iicount(TagValues.longValue(taskQueued, ATTR_IICOUNT))
            .additionalTags(additionalTags)
            .build();
    }

    private static TaskInfo toTaskInfo(Task task, List<CompilationTagInfo> additionalTags, List<UncommonTrapInfo> uncommonTraps) {
        if (task == null) return null;

        return TaskInfo.builder()
            .attributes(copyOf(task.getAttributes()))
            .stampMillis(TagValues.stampMillis(task))
            .compiler(compiler(task))
            .level(level(task))
            .compilationKind(kind(task))
            .iicount(TagValues.longValue(task, ATTR_IICOUNT))
            .failureReason(failureReason(task))
            .uncommonTraps(uncommonTraps)
            .additionalTags(additionalTags)
            .build();
    }

    private static List<UncommonTrapInfo> uncommonTraps(Task task, Tag taskDone) {
        if (task == null || task == taskDone) {
            return List.of();
        }

        List<UncommonTrapInfo> result = new ArrayList<>();

        Set<Tag> visited = Collections.newSetFromMap(new IdentityHashMap<>());
        visited.add(task);
        collectUncommonTraps(task, taskDone, visited, result);

        return Collections.unmodifiableList(result);
    }

    private static void collectUncommonTraps(Tag parent, Tag taskDone, Set<Tag> visited, List<UncommonTrapInfo> result) {
        List<Tag> children = parent.getChildren();
        if (children == null) return;

        for (Tag child : children) {
            if (child == null || child == taskDone || !visited.add(child)) {
                continue;
            }

            if (TAG_UNCOMMON_TRAP.equals(child.getName())) {
                result.add(new UncommonTrapInfo(TagValues.intValue(child, ATTR_BCI), copyOf(child.getAttributes())));
            }

            collectUncommonTraps(child, taskDone, visited, result);
        }
    }

    private static TaskDoneInfo toTaskDoneInfo(Tag taskDone, List<CompilationTagInfo> additionalTags) {
        if (taskDone == null) return null;

        return TaskDoneInfo.builder()
            .attributes(copyOf(taskDone.getAttributes()))
            .stampMillis(TagValues.stampMillis(taskDone))
            .success(TagValues.bool(taskDone, ATTR_SUCCESS))
            .nativeSize(TagValues.longValue(taskDone, ATTR_NMSIZE))
            .additionalTags(additionalTags)
            .build();
    }

    private static NmethodInfo toNmethodInfo(Tag nmethod, List<CompilationTagInfo> additionalTags) {
        if (nmethod == null) return null;

        return NmethodInfo.builder()
            .attributes(copyOf(nmethod.getAttributes()))
            .stampMillis(TagValues.stampMillis(nmethod))
            .compiler(compiler(nmethod))
            .level(level(nmethod))
            .compilationKind(kind(nmethod))
            .additionalTags(additionalTags)
            .build();
    }

    private static Compiler compiler(Tag tag) {
        return Compiler.classify(TagValues.string(tag, ATTR_COMPILER));
    }

    private static CompilationKind kind(Tag tag) {
        return CompilationKind.from(TagValues.string(tag, ATTR_COMPILE_KIND));
    }

    private static Level level(Tag tag) {
        Integer value = TagValues.intValue(tag, ATTR_LEVEL);
        return value == null ? null : Level.fromValue(value).orElse(null);
    }

    private static String failureReason(Tag tag) {
        if (tag == null || tag.getChildren() == null) {
            return null;
        }

        for (Tag child : tag.getChildren()) {
            if (!TAG_FAILURE.equals(child.getName())) continue;

            Map<String, String> attributes = child.getAttributes();
            String reason = attributes == null ? null : attributes.get(ATTR_REASON);

            return reason == null || reason.isBlank() ? null : reason.trim();
        }

        return null;
    }

    private static Map<String, String> copyOf(Map<String, String> attributes) {
        return attributes == null
            ? Map.of()
            : Collections.unmodifiableMap(new LinkedHashMap<>(attributes));
    }
}

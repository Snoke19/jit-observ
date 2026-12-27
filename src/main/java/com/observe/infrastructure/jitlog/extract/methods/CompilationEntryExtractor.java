package com.observe.infrastructure.jitlog.extract.methods;

import com.chrisnewland.jitwatch.model.Compilation;
import com.chrisnewland.jitwatch.model.Tag;
import com.chrisnewland.jitwatch.model.Task;
import com.observe.domain.compiled_methods.model.*;
import com.observe.domain.compiled_methods.model.CompilationEntry.NmethodInfo;
import com.observe.domain.compiled_methods.model.CompilationEntry.QueuedInfo;
import com.observe.domain.compiled_methods.model.CompilationEntry.TaskDoneInfo;
import com.observe.domain.compiled_methods.model.CompilationEntry.TaskInfo;
import com.observe.domain.compiled_methods.model.Compiler;
import com.observe.infrastructure.jitlog.extract.TagValues;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static com.chrisnewland.jitwatch.core.JITWatchConstants.*;

@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class CompilationEntryExtractor {

    private static final String ATTR_SUCCESS = "success";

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
        return Level.fromValue(TagValues.intValue(tag, ATTR_LEVEL)).orElse(null);
    }

    private static String failureReason(Tag tag) {
        if (tag == null || tag.getChildren() == null) {
            return null;
        }

        for (Tag child : tag.getChildren()) {
            if (child == null || !TAG_FAILURE.equals(child.getName())) continue;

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

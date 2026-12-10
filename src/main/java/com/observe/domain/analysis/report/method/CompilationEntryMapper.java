package com.observe.domain.analysis.report.method;

import com.chrisnewland.jitwatch.model.Compilation;
import com.chrisnewland.jitwatch.model.Tag;
import com.chrisnewland.jitwatch.model.Task;
import com.observe.domain.analysis.model.methods.CompilationEntry;
import com.observe.domain.analysis.model.methods.CompilationEntry.NmethodInfo;
import com.observe.domain.analysis.model.methods.CompilationEntry.QueuedInfo;
import com.observe.domain.analysis.model.methods.CompilationEntry.TaskDoneInfo;
import com.observe.domain.analysis.model.methods.CompilationEntry.TaskInfo;
import com.observe.domain.analysis.model.methods.CompilationKind;
import com.observe.domain.analysis.model.methods.Compiler;
import com.observe.domain.analysis.model.methods.Level;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

import static com.chrisnewland.jitwatch.core.JITWatchConstants.ATTR_COMPILE_KIND;
import static com.chrisnewland.jitwatch.core.JITWatchConstants.ATTR_COMPILER;
import static com.chrisnewland.jitwatch.core.JITWatchConstants.ATTR_IICOUNT;
import static com.chrisnewland.jitwatch.core.JITWatchConstants.ATTR_LEVEL;
import static com.chrisnewland.jitwatch.core.JITWatchConstants.ATTR_NMSIZE;
import static com.chrisnewland.jitwatch.core.JITWatchConstants.ATTR_REASON;
import static com.chrisnewland.jitwatch.core.JITWatchConstants.TAG_FAILURE;

public final class CompilationEntryMapper {

    private static final String ATTR_SUCCESS = "success";

    private CompilationEntryMapper() {
    }

    static CompilationEntry toEntry(Compilation compilation) {
        Tag nmethod = compilation.getTagNMethod();
        Tag queued = compilation.getTagTaskQueued();
        Task task = compilation.getTagTask();
        Tag taskDone = compilation.getTagTaskDone();

        return CompilationEntry.builder()
            .compileId(compilation.getCompileID())
            .queued(toQueuedInfo(queued))
            .task(toTaskInfo(task))
            .taskDone(toTaskDoneInfo(taskDone))
            .nmethod(toNmethodInfo(nmethod))
            .build();
    }

    private static QueuedInfo toQueuedInfo(Tag tag) {
        if (tag == null) return null;

        return QueuedInfo.builder()
            .attributes(copyOf(tag.getAttributes()))
            .stampSeconds(TagValues.stampSeconds(tag))
            .level(level(tag))
            .iicount(TagValues.longValue(tag, ATTR_IICOUNT))
            .build();
    }

    private static TaskInfo toTaskInfo(Task tag) {
        if (tag == null) return null;

        return TaskInfo.builder()
            .attributes(copyOf(tag.getAttributes()))
            .stampSeconds(TagValues.stampSeconds(tag))
            .compiler(compiler(tag))
            .level(level(tag))
            .compilationKind(kind(tag))
            .iicount(TagValues.longValue(tag, ATTR_IICOUNT))
            .failureReason(failureReason(tag))
            .build();
    }

    private static TaskDoneInfo toTaskDoneInfo(Tag tag) {
        if (tag == null) return null;

        return TaskDoneInfo.builder()
            .attributes(copyOf(tag.getAttributes()))
            .success(TagValues.bool(tag, ATTR_SUCCESS))
            .nativeSize(TagValues.longValue(tag, ATTR_NMSIZE))
            .build();
    }

    private static NmethodInfo toNmethodInfo(Tag tag) {
        if (tag == null) return null;

        return NmethodInfo.builder()
            .attributes(copyOf(tag.getAttributes()))
            .stampSeconds(TagValues.stampSeconds(tag))
            .compiler(compiler(tag))
            .level(level(tag))
            .compilationKind(kind(tag))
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
        if (tag == null) return null;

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

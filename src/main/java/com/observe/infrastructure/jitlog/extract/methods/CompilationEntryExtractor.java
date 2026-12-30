package com.observe.infrastructure.jitlog.extract.methods;

import com.chrisnewland.jitwatch.model.Compilation;
import com.chrisnewland.jitwatch.model.Tag;
import com.chrisnewland.jitwatch.model.Task;
import com.observe.domain.compiled_methods.model.CompilationEntry;
import com.observe.domain.compiled_methods.model.CompilationTagInfo;
import com.observe.domain.compiled_methods.model.UncommonTrapInfo;
import com.observe.infrastructure.jitlog.extract.TagNumbers;
import com.observe.infrastructure.jitlog.extract.TagStamps;
import com.observe.infrastructure.jitlog.extract.TagStrings;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import java.util.List;

import static com.chrisnewland.jitwatch.core.JITWatchConstants.ATTR_IICOUNT;
import static com.chrisnewland.jitwatch.core.JITWatchConstants.ATTR_NMSIZE;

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
            .queued(extractQueuedInfo(queued, tags.queuedTags()))
            .task(extractTaskInfo(task, tags.taskTags(), tags.uncommonTraps()))
            .taskDone(extractTaskDoneInfo(taskDone, tags.taskDoneTags()))
            .nmethod(extractNmethodInfo(nmethod, tags.nmethodTags()))
            .build();
    }

    private static CompilationEntry.NmethodInfo extractNmethodInfo(Tag nmethod, List<CompilationTagInfo> additionalTags) {
        if (nmethod == null) return null;

        return CompilationEntry.NmethodInfo.builder()
            .attributes(CompilationTagSupport.unmodifiableCopy(nmethod.getAttributes()))
            .stampMillis(TagStamps.stampMillis(nmethod))
            .compiler(CompilationTagSupport.compiler(nmethod))
            .level(CompilationTagSupport.level(nmethod))
            .compilationKind(CompilationTagSupport.kind(nmethod))
            .additionalTags(additionalTags)
            .build();
    }

    private static CompilationEntry.TaskDoneInfo extractTaskDoneInfo(Tag taskDone, List<CompilationTagInfo> additionalTags) {
        if (taskDone == null) return null;

        return CompilationEntry.TaskDoneInfo.builder()
            .attributes(CompilationTagSupport.unmodifiableCopy(taskDone.getAttributes()))
            .stampMillis(TagStamps.stampMillis(taskDone))
            .success(TagStrings.bool(taskDone, ATTR_SUCCESS))
            .nativeSize(TagNumbers.longValue(taskDone, ATTR_NMSIZE))
            .additionalTags(additionalTags)
            .build();
    }

    private static CompilationEntry.TaskInfo extractTaskInfo(Task task, List<CompilationTagInfo> additionalTags, List<UncommonTrapInfo> uncommonTraps) {
        if (task == null) return null;

        return CompilationEntry.TaskInfo.builder()
            .attributes(CompilationTagSupport.unmodifiableCopy(task.getAttributes()))
            .stampMillis(TagStamps.stampMillis(task))
            .compiler(CompilationTagSupport.compiler(task))
            .level(CompilationTagSupport.level(task))
            .compilationKind(CompilationTagSupport.kind(task))
            .iicount(TagNumbers.longValue(task, ATTR_IICOUNT))
            .failureReason(CompilationTagSupport.failureReason(task))
            .uncommonTraps(uncommonTraps)
            .additionalTags(additionalTags)
            .build();
    }

    private static CompilationEntry.QueuedInfo extractQueuedInfo(Tag taskQueued, List<CompilationTagInfo> additionalTags) {
        if (taskQueued == null) return null;

        return CompilationEntry.QueuedInfo.builder()
            .attributes(CompilationTagSupport.unmodifiableCopy(taskQueued.getAttributes()))
            .stampMillis(TagStamps.stampMillis(taskQueued))
            .compiler(CompilationTagSupport.compiler(taskQueued))
            .level(CompilationTagSupport.level(taskQueued))
            .iicount(TagNumbers.longValue(taskQueued, ATTR_IICOUNT))
            .additionalTags(additionalTags)
            .build();
    }
}

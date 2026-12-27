package com.observe.infrastructure.jitlog.extract.methods;

import com.chrisnewland.jitwatch.model.Compilation;
import com.chrisnewland.jitwatch.model.Tag;
import com.chrisnewland.jitwatch.model.Task;
import com.observe.domain.compiled_methods.model.CompilationEntry;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class CompilationEntryExtractor {

    public static CompilationEntry toEntry(Compilation compilation) {
        Tag nmethod = compilation.getTagNMethod();
        Tag queued = compilation.getTagTaskQueued();
        Task task = compilation.getTagTask();
        Tag taskDone = compilation.getTagTaskDone();
        CompilationTagsExtractor.Extraction tags = CompilationTagsExtractor.extract(compilation);

        return CompilationEntry.builder()
            .compileId(compilation.getCompileID())
            .queued(QueuedInfoExtractor.extract(queued, tags.queuedTags()))
            .task(TaskInfoExtractor.extract(task, tags.taskTags(), tags.uncommonTraps()))
            .taskDone(TaskDoneInfoExtractor.extract(taskDone, tags.taskDoneTags()))
            .nmethod(NmethodInfoExtractor.extract(nmethod, tags.nmethodTags()))
            .build();
    }
}

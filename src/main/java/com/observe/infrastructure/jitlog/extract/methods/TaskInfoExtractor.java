package com.observe.infrastructure.jitlog.extract.methods;

import com.chrisnewland.jitwatch.model.Task;
import com.observe.domain.compiled_methods.model.CompilationEntry.TaskInfo;
import com.observe.domain.compiled_methods.model.CompilationTagInfo;
import com.observe.domain.compiled_methods.model.UncommonTrapInfo;
import com.observe.infrastructure.jitlog.extract.TagNumbers;
import com.observe.infrastructure.jitlog.extract.TagStamps;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import java.util.List;

import static com.chrisnewland.jitwatch.core.JITWatchConstants.ATTR_IICOUNT;

@NoArgsConstructor(access = AccessLevel.PRIVATE)
final class TaskInfoExtractor {

    static TaskInfo extract(Task task, List<CompilationTagInfo> additionalTags, List<UncommonTrapInfo> uncommonTraps) {
        if (task == null) return null;

        return TaskInfo.builder()
            .attributes(CompilationTagSupport.copyOf(task.getAttributes()))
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
}

package com.observe.infrastructure.jitlog.extract.methods;

import com.chrisnewland.jitwatch.model.Tag;
import com.observe.domain.compiled_methods.model.CompilationEntry.TaskDoneInfo;
import com.observe.domain.compiled_methods.model.CompilationTagInfo;
import com.observe.infrastructure.jitlog.extract.TagNumbers;
import com.observe.infrastructure.jitlog.extract.TagStamps;
import com.observe.infrastructure.jitlog.extract.TagStrings;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import java.util.List;

import static com.chrisnewland.jitwatch.core.JITWatchConstants.ATTR_NMSIZE;

@NoArgsConstructor(access = AccessLevel.PRIVATE)
final class TaskDoneInfoExtractor {

    private static final String ATTR_SUCCESS = "success";

    static TaskDoneInfo extract(Tag taskDone, List<CompilationTagInfo> additionalTags) {
        if (taskDone == null) return null;

        return TaskDoneInfo.builder()
            .attributes(CompilationTagSupport.copyOf(taskDone.getAttributes()))
            .stampMillis(TagStamps.stampMillis(taskDone))
            .success(TagStrings.bool(taskDone, ATTR_SUCCESS))
            .nativeSize(TagNumbers.longValue(taskDone, ATTR_NMSIZE))
            .additionalTags(additionalTags)
            .build();
    }
}

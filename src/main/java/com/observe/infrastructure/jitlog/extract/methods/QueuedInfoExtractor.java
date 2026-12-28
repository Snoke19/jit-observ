package com.observe.infrastructure.jitlog.extract.methods;

import com.chrisnewland.jitwatch.model.Tag;
import com.observe.domain.compiled_methods.model.CompilationEntry.QueuedInfo;
import com.observe.domain.compiled_methods.model.CompilationTagInfo;
import com.observe.infrastructure.jitlog.extract.TagNumbers;
import com.observe.infrastructure.jitlog.extract.TagStamps;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import java.util.List;

import static com.chrisnewland.jitwatch.core.JITWatchConstants.ATTR_IICOUNT;

@NoArgsConstructor(access = AccessLevel.PRIVATE)
final class QueuedInfoExtractor {

    static QueuedInfo extract(Tag taskQueued, List<CompilationTagInfo> additionalTags) {
        if (taskQueued == null) return null;

        return QueuedInfo.builder()
            .attributes(CompilationTagSupport.copyOf(taskQueued.getAttributes()))
            .stampMillis(TagStamps.stampMillis(taskQueued))
            .compiler(CompilationTagSupport.compiler(taskQueued))
            .level(CompilationTagSupport.level(taskQueued))
            .iicount(TagNumbers.longValue(taskQueued, ATTR_IICOUNT))
            .additionalTags(additionalTags)
            .build();
    }
}

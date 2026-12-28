package com.observe.infrastructure.jitlog.extract.methods;

import com.chrisnewland.jitwatch.model.Tag;
import com.observe.domain.compiled_methods.model.CompilationEntry.NmethodInfo;
import com.observe.domain.compiled_methods.model.CompilationTagInfo;
import com.observe.infrastructure.jitlog.extract.TagStamps;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import java.util.List;

@NoArgsConstructor(access = AccessLevel.PRIVATE)
final class NmethodInfoExtractor {

    static NmethodInfo extract(Tag nmethod, List<CompilationTagInfo> additionalTags) {
        if (nmethod == null) return null;

        return NmethodInfo.builder()
            .attributes(CompilationTagSupport.copyOf(nmethod.getAttributes()))
            .stampMillis(TagStamps.stampMillis(nmethod))
            .compiler(CompilationTagSupport.compiler(nmethod))
            .level(CompilationTagSupport.level(nmethod))
            .compilationKind(CompilationTagSupport.kind(nmethod))
            .additionalTags(additionalTags)
            .build();
    }
}

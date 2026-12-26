package com.observe.domain.jitlog;

import com.observe.domain.compiled_methods.model.CompiledMethodsInfo;
import com.observe.domain.jitlog.extract.cache.CodeCacheEventInfo;
import com.observe.domain.jitlog.extract.compilation_timeline.CompilationTimelineEvent;
import com.observe.domain.jitlog.extract.info.ParserInfo;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.ArrayList;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public final class AnalysisReport {

    private ParserInfo parserInfo;
    private CompiledMethodsInfo compiledMethodsInfo;

    @Builder.Default
    private List<CompilationTimelineEvent> compilationTimeline = new ArrayList<>();

    @Builder.Default
    private List<CodeCacheEventInfo> codeCacheEvents = new ArrayList<>();
}

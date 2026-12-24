package com.observe.domain.analysis;

import com.observe.domain.analysis.report.codecache.CodeCacheEventInfo;
import com.observe.domain.analysis.report.deoptimization.DeoptimizationInfo;
import com.observe.domain.analysis.report.parserinfo.ParserInfo;
import com.observe.domain.analysis.report.timeline.CompilationTimelineEvent;
import com.observe.domain.compiled_methods.model.CompiledMethodsInfo;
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

    @Builder.Default
    private List<DeoptimizationInfo> deoptimizationTimeline = new ArrayList<>();
}

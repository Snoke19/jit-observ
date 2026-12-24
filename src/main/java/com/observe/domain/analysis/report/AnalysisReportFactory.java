package com.observe.domain.analysis.report;

import com.observe.domain.analysis.AnalysisReport;
import com.observe.domain.analysis.report.codecache.CodeCacheEventInfo;
import com.observe.domain.analysis.report.deoptimization.DeoptimizationInfo;
import com.observe.domain.analysis.report.parserinfo.ParserInfo;
import com.observe.domain.analysis.report.parserinfo.ParserInfoExtractor;
import com.observe.domain.analysis.report.timeline.CompilationTimelineEvent;
import com.observe.domain.compiled_methods.model.CompiledMethodsInfo;
import com.observe.domain.jitlog.extract.CodeCacheEventsExtractor;
import com.observe.domain.jitlog.extract.CompilationTimelineExtractor;
import com.observe.domain.jitlog.extract.CompiledMethodsExtractor;
import com.observe.domain.jitlog.extract.DeoptimizationExtractor;
import com.observe.domain.jitlog.parser.ParseCollector;
import com.observe.domain.jitlog.parser.ParserConfigurer;
import lombok.Builder;

import java.util.List;
import java.util.Optional;

@Builder
public final class AnalysisReportFactory {

    private final ParserInfoExtractor parserInfoExtractor;
    private final CompiledMethodsExtractor compiledMethodsExtractor;
    private final CodeCacheEventsExtractor codeCacheEventsExtractor;

    private final String logFile;
    private final ParseCollector collected;
    private final ParserConfigurer.ResolvedLocations configuredLocations;

    public AnalysisReport analysisReport() {
        CompiledMethodsInfo compiledMethods = Optional.ofNullable(compiledMethodsExtractor)
            .map(CompiledMethodsExtractor::buildCompiledMethods)
            .orElse(null);

        ParserInfo parserInfo = Optional.ofNullable(parserInfoExtractor)
            .map(extractor -> extractor.buildParserInfo(logFile, configuredLocations, collected))
            .orElse(null);

        List<CompilationTimelineEvent> timeline = Optional.ofNullable(collected)
            .map(c -> CompilationTimelineExtractor.extract(c.jitEvents(), compiledMethods))
            .orElse(List.of());

        List<CodeCacheEventInfo> codeCacheEvents = Optional.ofNullable(codeCacheEventsExtractor)
            .map(CodeCacheEventsExtractor::extract)
            .orElse(List.of());

        List<DeoptimizationInfo> deoptimizationTimeline = Optional.ofNullable(collected)
            .map(c -> DeoptimizationExtractor.extract(
                c.runtimeDeoptimizationTags(), compiledMethods, c.compileIdMethods()))
            .orElse(List.of());

        return AnalysisReport.builder()
            .parserInfo(parserInfo)
            .compiledMethodsInfo(compiledMethods)
            .compilationTimeline(timeline)
            .codeCacheEvents(codeCacheEvents)
            .deoptimizationTimeline(deoptimizationTimeline)
            .build();
    }
}

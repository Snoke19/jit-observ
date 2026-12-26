package com.observe.domain.jitlog;

import com.observe.domain.compiled_methods.model.CompiledMethodsInfo;
import com.observe.domain.jitlog.extract.cache.CodeCacheEventInfo;
import com.observe.domain.jitlog.extract.cache.CodeCacheEventsExtractor;
import com.observe.domain.jitlog.extract.compilation_timeline.CompilationTimelineEvent;
import com.observe.domain.jitlog.extract.compilation_timeline.CompilationTimelineExtractor;
import com.observe.domain.jitlog.extract.info.ParserInfo;
import com.observe.domain.jitlog.extract.info.ParserInfoExtractor;
import com.observe.domain.jitlog.extract.methods.CompiledMethodsExtractor;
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

        return AnalysisReport.builder()
            .parserInfo(parserInfo)
            .compiledMethodsInfo(compiledMethods)
            .compilationTimeline(timeline)
            .codeCacheEvents(codeCacheEvents)
            .build();
    }
}

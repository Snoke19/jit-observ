package com.observe.domain.jitlog.parser;

import com.observe.domain.compiled_methods.model.CompiledMethodsInfo;
import com.observe.domain.jitlog.extract.cache.CodeCacheEventsExtractor;
import com.observe.domain.jitlog.extract.compilation_timeline.CompilationTimelineExtractor;
import com.observe.domain.jitlog.extract.info.ParserInfoExtractor;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import java.util.Objects;

@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class AnalysisReportFactory {

    public static AnalysisReport build(String logName,
                                       ParserInfoExtractor parserInfo,
                                       CodeCacheEventsExtractor codeCache,
                                       ParseCollector collected,
                                       ParserConfigurer.ResolvedLocations locations,
                                       CompiledMethodsInfo methods) {
        Objects.requireNonNull(methods, "methods");

        return AnalysisReport.builder()
            .parserInfo(parserInfo.buildParserInfo(logName, locations, collected))
            .compilationTimeline(CompilationTimelineExtractor.extractCollected(collected, methods))
            .codeCacheEvents(codeCache.extract())
            .build();
    }
}
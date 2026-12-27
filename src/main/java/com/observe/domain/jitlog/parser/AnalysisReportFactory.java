package com.observe.domain.jitlog.parser;

import com.observe.domain.compiled_methods.model.CompiledMethodsInfo;
import com.observe.domain.jitlog.extract.cache.CodeCacheEventInfo;
import com.observe.domain.jitlog.extract.cache.CodeCacheEventsExtractor;
import com.observe.domain.jitlog.extract.compilation_timeline.CompilationTimelineEvent;
import com.observe.domain.jitlog.extract.compilation_timeline.CompilationTimelineExtractor;
import com.observe.domain.jitlog.extract.info.ParserInfo;
import com.observe.domain.jitlog.extract.info.ParserInfoExtractor;
import com.observe.domain.jitlog.extract.methods.CompiledMethodsExtractor;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import java.util.List;
import java.util.Objects;

@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class AnalysisReportFactory {

    public static Built build(ParsedSession session) {
        Objects.requireNonNull(session, "session");

        CompiledMethodsInfo methods = new CompiledMethodsExtractor(session).extract();

        ParserInfo parserInfo = new ParserInfoExtractor(session).extract();
        List<CompilationTimelineEvent> timeline = new CompilationTimelineExtractor(session, methods).extract();
        List<CodeCacheEventInfo> codeCacheEvents = new CodeCacheEventsExtractor(session).extract();

        AnalysisReport report = AnalysisReport.builder()
            .parserInfo(parserInfo)
            .compilationTimeline(timeline)
            .codeCacheEvents(codeCacheEvents)
            .build();

        return new Built(report, methods);
    }

    public record Built(AnalysisReport report, CompiledMethodsInfo compiledMethods) {
    }
}
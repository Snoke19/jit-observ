package com.observe.domain.analysis.report;

import com.observe.domain.analysis.model.AnalysisReport;
import com.observe.domain.analysis.model.CompilationTimelineEvent;
import com.observe.domain.analysis.model.ParserInfo;
import com.observe.domain.analysis.model.methods.CompiledMethodsInfo;
import com.observe.domain.analysis.parser.ParseCollector;
import com.observe.domain.analysis.parser.configuration.ParserConfigurer;
import com.observe.domain.analysis.report.methods.CompiledMethodsExtractor;
import com.observe.domain.analysis.report.parserinfo.ParserInfoExtractor;
import com.observe.domain.analysis.report.timeline.CompilationTimelineExtractor;
import lombok.Builder;

import java.util.List;
import java.util.Optional;

@Builder
public final class AnalysisReportFactory {

    private final ParserInfoExtractor parserInfoExtractor;
    private final CompiledMethodsExtractor compiledMethodsExtractor;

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

        return new AnalysisReport(parserInfo, compiledMethods, timeline);
    }
}

package com.observe.domain.analysis.report;

import com.observe.domain.analysis.model.AnalysisReport;
import com.observe.domain.analysis.model.CompilationTimelineEvent;
import com.observe.domain.analysis.model.methods.CompiledMethodsInfo;
import com.observe.domain.analysis.parser.ParseCollector;
import com.observe.domain.analysis.parser.configuration.ParserConfigurer;
import com.observe.domain.analysis.report.methods.CompiledMethodsExtractor;
import com.observe.domain.analysis.report.parserinfo.ParserInfoExtractor;
import lombok.Builder;

import java.util.List;

@Builder
public final class AnalysisReportFactory {

    private final ParserInfoExtractor parserInfoExtractor;
    private final CompiledMethodsExtractor compiledMethodsExtractor;

    private final String logFile;
    private final ParseCollector collected;
    private final ParserConfigurer.ResolvedLocations configuredLocations;

    public AnalysisReport analysisReport() {
        // Build exactly once: CompiledMethodInfo creates its UUID here, and the
        // timeline must reference those same IDs rather than regenerated ones.
        CompiledMethodsInfo compiledMethods = compiledMethodsExtractor == null
            ? null
            : compiledMethodsExtractor.buildCompiledMethods();

        List<CompilationTimelineEvent> timeline =
            collected == null || collected.jitEvents().isEmpty()
                ? List.of()
                : CompilationTimelineExtractor.extract(collected.jitEvents(), compiledMethods);

        return new AnalysisReport(
            parserInfoExtractor == null
                ? null
                : parserInfoExtractor.buildParserInfo(logFile, configuredLocations, collected),
            compiledMethods,
            timeline
        );
    }
}

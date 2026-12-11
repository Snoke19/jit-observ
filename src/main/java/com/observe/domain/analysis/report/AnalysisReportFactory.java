package com.observe.domain.analysis.report;

import com.observe.domain.analysis.model.AnalysisReport;
import com.observe.domain.analysis.parser.ParseCollector;
import com.observe.domain.analysis.parser.configuration.ParserConfigurer;
import com.observe.domain.analysis.report.methods.CompiledMethodsExtractor;
import com.observe.domain.analysis.report.parserinfo.ParserInfoExtractor;
import lombok.Builder;

@Builder
public final class AnalysisReportFactory {

    private final ParserInfoExtractor parserInfoExtractor;
    private final CompiledMethodsExtractor compiledMethodsExtractor;

    private final String logFile;
    private final ParseCollector collected;
    private final ParserConfigurer.ResolvedLocations configuredLocations;

    public AnalysisReport analysisReport() {
        return new AnalysisReport(
            parserInfoExtractor == null ? null : parserInfoExtractor.buildParserInfo(logFile, configuredLocations, collected),
            compiledMethodsExtractor == null ? null : compiledMethodsExtractor.buildCompiledMethods()
        );
    }
}
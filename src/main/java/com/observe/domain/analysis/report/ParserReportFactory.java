package com.observe.domain.analysis.report;

import com.observe.domain.analysis.model.AnalysisReport;
import com.observe.domain.analysis.parser.ParseCollector;
import com.observe.domain.analysis.parser.configuration.SessionParserConfigurer;
import com.observe.domain.analysis.report.info.ParserInfoExtractor;
import com.observe.domain.analysis.report.method.CompiledMethodsExtractor;
import lombok.Builder;

@Builder
public final class ParserReportFactory {

    private final ParserInfoExtractor parserInfoExtractor;
    private final CompiledMethodsExtractor compiledMethodsExtractor;

    private final String logFile;
    private final ParseCollector collected;
    private final SessionParserConfigurer.ResolvedLocations configuredLocations;

    public AnalysisReport analysisReport() {
        return new AnalysisReport(
            parserInfoExtractor == null ? null : parserInfoExtractor.buildParserInfo(logFile, configuredLocations, collected),
            compiledMethodsExtractor == null ? null : compiledMethodsExtractor.buildCompiledMethods()
        );
    }
}
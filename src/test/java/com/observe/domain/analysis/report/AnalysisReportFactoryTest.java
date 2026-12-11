package com.observe.domain.analysis.report;

import com.chrisnewland.jitwatch.parser.ILogParser;
import com.observe.domain.analysis.model.AnalysisReport;
import com.observe.domain.analysis.parser.LogFormat;
import com.observe.domain.analysis.parser.ParseCollector;
import com.observe.domain.analysis.parser.ParserFactory;
import com.observe.domain.analysis.report.methods.CompiledMethodsExtractor;
import com.observe.domain.analysis.report.parserinfo.ParserInfoExtractor;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("AnalysisReportFactory with optional extractors")
class AnalysisReportFactoryTest {

    private final ILogParser parser = ParserFactory.create(LogFormat.HOTSPOT, new ParseCollector());

    @Test
    @DisplayName("only the parser-info extractor builds a report without compiled methods")
    void test_parser_info_extractor_only() {
        AnalysisReport report = AnalysisReportFactory.builder()
            .parserInfoExtractor(new ParserInfoExtractor(parser, LogFormat.HOTSPOT))
            .logFile("hotspot.log")
            .build()
            .analysisReport();

        assertThat(report.getParserInfo()).isNotNull();
        assertThat(report.getParserInfo().getLogFile()).isEqualTo("hotspot.log");
        assertThat(report.getCompiledMethodsInfo()).isNull();
    }

    @Test
    @DisplayName("only the compiled-methods extractor builds a report without parser info")
    void test_compiled_methods_extractor_only() {
        AnalysisReport report = AnalysisReportFactory.builder()
            .compiledMethodsExtractor(new CompiledMethodsExtractor(parser))
            .build()
            .analysisReport();

        assertThat(report.getCompiledMethodsInfo()).isNotNull();
        assertThat(report.getCompiledMethodsInfo().getMethods()).isEmpty();
        assertThat(report.getParserInfo()).isNull();
    }

    @Test
    @DisplayName("no extractors build an empty report instead of failing")
    void test_no_extractors() {
        AnalysisReport report = AnalysisReportFactory.builder().build().analysisReport();

        assertThat(report.getParserInfo()).isNull();
        assertThat(report.getCompiledMethodsInfo()).isNull();
    }
}

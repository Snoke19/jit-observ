package com.observe.domain.analysis.report;

import com.observe.domain.analysis.model.AnalysisReport;
import com.observe.domain.analysis.model.ParserInfo;
import com.observe.domain.analysis.parser.ParseCollector;
import com.observe.domain.analysis.parser.SessionParserConfigurer;

import java.util.Objects;

/**
 * Composition root for building a report from one parsed JIT log.
 *
 * <p>Usage: parse the log with a {@link ParseCollector} as both the JIT listener
 * and the parse-error listener, then call {@link #build()}:</p>
 * <pre>
 * ParseCollector collected = new ParseCollector();
 * ILogParser parser = new HotSpotLogParser(collected);
 * ResolvedLocations locations = SessionParserConfigurer.configure(parser, tempFile, configuration);
 * parser.processLogFile(tempFile, collected);
 *
 * AnalysisReport report = new AnalysisReportFactory(
 *         new ParserInfoExtractor(parser, LogFormat.HOTSPOT),
 *         "hotspot.log", collected, locations).build();
 * </pre>
 *
 * <p>The {@code logFile} is a display name only (currently the uploaded
 * filename, null when unknown): it is recorded on the report and served via
 * the API, so it must never be a server-local filesystem path. Currently
 * collects only the ParserInfo piece; further pieces will be collected here
 * as they land.</p>
 */
public final class AnalysisReportFactory {

    private final ParserInfoExtractor builder;
    private final String logFile;
    private final ParseCollector collected;
    private final SessionParserConfigurer.ResolvedLocations configuredLocations;

    public AnalysisReportFactory(ParserInfoExtractor builder,
                                 String logFile,
                                 ParseCollector collected,
                                 SessionParserConfigurer.ResolvedLocations configuredLocations) {
        this.builder = Objects.requireNonNull(builder, "builder");
        this.logFile = logFile;
        this.collected = Objects.requireNonNull(collected, "collected");
        this.configuredLocations = configuredLocations;
    }

    /**
     * Builds a fresh {@link AnalysisReport}. Safe to call repeatedly: each call
     * produces an independent {@link ParserInfo} (the collector's lists are
     * copied in, never aliased).
     */
    public AnalysisReport build() {
        return new AnalysisReport(collectParserInfo());
    }

    private ParserInfo collectParserInfo() {
        return builder.buildParserInfo(logFile, configuredLocations, collected);
    }
}
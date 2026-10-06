package com.observe.analysis.report;

import com.observe.analysis.model.ParserInfo;
import com.observe.analysis.parser.ParseCollector;

import java.util.Objects;

/**
 * Composition root for building a report from one parsed JIT log.
 *
 * <p>Usage: parse the log with a {@link ParseCollector} as both the JIT listener
 * and the parse-error listener, then call {@link #build()}:</p>
 * <pre>
 * ParseCollector collected = new ParseCollector();
 * ILogParser parser = new HotSpotLogParser(collected);
 * parser.processLogFile(tempFile, collected);
 *
 * ReportRunner runner = new ReportRunnerFactory(
 *         new JitReportBuilder(parser), "hotspot.log", collected).build();
 * </pre>
 *
 * <p>The {@code logFile} is a display name only (currently the uploaded
 * filename, null when unknown): it is recorded on the report and served via
 * the API, so it must never be a server-local filesystem path. Currently
 * collects only the ParserInfo piece; further pieces will be collected here
 * as they land.</p>
 */
public final class ReportRunnerFactory {

    private final JitReportBuilder builder;
    private final String logFile;
    private final ParseCollector collected;

    public ReportRunnerFactory(JitReportBuilder builder, String logFile, ParseCollector collected) {
        this.builder = Objects.requireNonNull(builder, "builder");
        this.logFile = logFile;
        this.collected = Objects.requireNonNull(collected, "collected");
    }

    /**
     * Builds a fresh {@link ReportRunner}. Safe to call repeatedly: each call
     * produces an independent {@link ParserInfo} (the collector's lists are
     * copied in, never aliased).
     */
    public ReportRunner build() {
        return new ReportRunner(collectParserInfo());
    }

    private ParserInfo collectParserInfo() {
        ParserInfo info = builder.buildParserInfo(logFile);
        info.getParseErrors().addAll(collected.errors());
        info.getLogMessages().addAll(collected.messages());
        return info;
    }
}
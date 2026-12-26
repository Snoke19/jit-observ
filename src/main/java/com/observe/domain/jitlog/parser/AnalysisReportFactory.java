package com.observe.domain.jitlog.parser;

import com.observe.domain.compiled_methods.model.CompiledMethodsInfo;
import com.observe.domain.jitlog.extract.cache.CodeCacheEventInfo;
import com.observe.domain.jitlog.extract.cache.CodeCacheEventsExtractor;
import com.observe.domain.jitlog.extract.compilation_timeline.CompilationTimelineEvent;
import com.observe.domain.jitlog.extract.compilation_timeline.CompilationTimelineExtractor;
import com.observe.domain.jitlog.extract.info.ParserInfo;
import com.observe.domain.jitlog.extract.info.ParserInfoExtractor;
import com.observe.domain.jitlog.extract.methods.CompiledMethodsExtractor;
import lombok.Builder;

import java.util.List;
import java.util.Optional;

/**
 * Builds both halves of one session's analysis from the already-parsed
 * JITWatch model: the file-persisted {@link AnalysisReport} and the
 * SQL-persisted {@link CompiledMethodsReport}. Kept as a single factory
 * (rather than two) because several outputs share the same input —
 * {@code compiledMethods} feeds both the SQL-bound report and the
 * compilation-timeline correlation inside the file-bound one — so building
 * them together avoids re-deriving that shared state twice.
 */
@Builder
public final class AnalysisReportFactory {

    private final ParserInfoExtractor parserInfoExtractor;
    private final CompiledMethodsExtractor compiledMethodsExtractor;
    private final CodeCacheEventsExtractor codeCacheEventsExtractor;

    private final String logFile;
    private final ParseCollector collected;
    private final ParserConfigurer.ResolvedLocations configuredLocations;

    /**
     * The compiled methods extracted from this parse, shared between
     * {@link #analysisReport()} (for timeline correlation) and
     * {@link #compiledMethodsReport()} (for SQL persistence). Computed once,
     * on first access, regardless of which method is called first or whether
     * both are called.
     */
    private CompiledMethodsInfo compiledMethods;

    public AnalysisReport analysisReport() {
        CompiledMethodsInfo methods = compiledMethods();

        ParserInfo parserInfo = Optional.ofNullable(parserInfoExtractor)
            .map(extractor -> extractor.buildParserInfo(logFile, configuredLocations, collected))
            .orElse(null);

        List<CompilationTimelineEvent> timeline = Optional.ofNullable(collected)
            .map(c -> CompilationTimelineExtractor.extract(c.jitEvents(), methods))
            .orElse(List.of());

        List<CodeCacheEventInfo> codeCacheEvents = Optional.ofNullable(codeCacheEventsExtractor)
            .map(CodeCacheEventsExtractor::extract)
            .orElse(List.of());

        return AnalysisReport.builder()
            .parserInfo(parserInfo)
            .compilationTimeline(timeline)
            .codeCacheEvents(codeCacheEvents)
            .build();
    }

    public CompiledMethodsReport compiledMethodsReport() {
        return new CompiledMethodsReport(compiledMethods());
    }

    private CompiledMethodsInfo compiledMethods() {
        if (compiledMethods == null) {
            compiledMethods = Optional.ofNullable(compiledMethodsExtractor)
                .map(CompiledMethodsExtractor::buildCompiledMethods)
                .orElse(null);
        }

        return compiledMethods;
    }

    /**
     * The part of one session's analysis that is persisted to the
     * compiled_methods SQL table (see SessionService.persistCompiledMethods /
     * CompiledMethodRepository.saveAll) rather than to the JSON report file.
     * Kept out of {@link AnalysisReport} entirely, rather than merely
     * {@code @JsonIgnore}d on it, so the storage split is visible in the type
     * signature of anything that produces or consumes session analysis results —
     * a caller that only has an AnalysisReport simply has no compiled-methods
     * field to misuse or forget to ignore.
     */
    public record CompiledMethodsReport(CompiledMethodsInfo compiledMethods) {
    }
}
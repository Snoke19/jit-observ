package com.observe.infrastructure.jitlog.parser;

import com.chrisnewland.jitwatch.core.JITWatchConfig;
import com.chrisnewland.jitwatch.model.IReadOnlyJITDataModel;
import com.chrisnewland.jitwatch.parser.ILogParser;
import com.observe.domain.compiled_methods.model.CompiledMethodsInfo;
import com.observe.domain.jitlog.parser.AnalysisReport;
import com.observe.domain.jitlog.parser.CodeCacheEventInfo;
import com.observe.domain.jitlog.parser.CompilationTimelineEvent;
import com.observe.domain.jitlog.parser.ParserInfo;
import com.observe.infrastructure.jitlog.extract.cache.CodeCacheEventsExtractor;
import com.observe.infrastructure.jitlog.extract.compilation_timeline.CompilationTimelineExtractor;
import com.observe.infrastructure.jitlog.extract.info.ParserInfoExtractor;
import com.observe.infrastructure.jitlog.extract.info.records.ParseDiagnostics;
import com.observe.infrastructure.jitlog.extract.info.records.ParserInfoContext;
import com.observe.infrastructure.jitlog.extract.info.records.SessionMetadata;
import com.observe.infrastructure.jitlog.extract.methods.CompiledMethodsExtractor;
import com.observe.infrastructure.jitlog.parser.execution.JitWatchEventSnapshot;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import java.util.List;
import java.util.Objects;

@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class AnalysisReportFactory {

    public static Built build(ParsedSession parsedSession) {
        Objects.requireNonNull(parsedSession, "parsedSession");

        ILogParser parser = parsedSession.results().parser();
        IReadOnlyJITDataModel model = Objects.requireNonNull(parser.getModel(), "parser model");
        JITWatchConfig config = parser.getConfig();
        List<String> effectiveClassLocations = config == null ? List.of() : config.getAllClassLocations();

        CompiledMethodsInfo methods = CompiledMethodsExtractor.extract(model, effectiveClassLocations);
        JitWatchEventSnapshot events = parsedSession.results().events();

        ParserInfoContext context = new ParserInfoContext(
            parsedSession.results().logFile(),
            parser,
            parsedSession.parseCompleted(),
            createSessionMetadata(parsedSession),
            parsedSession.results().locations(),
            createParseDiagnostics(events),
            parsedSession.results().jvmLogHeader()
        );
        ParserInfo parserInfo = ParserInfoExtractor.extract(context);

        List<CompilationTimelineEvent> timeline = CompilationTimelineExtractor.extract(events, methods);
        List<CodeCacheEventInfo> codeCacheEvents = CodeCacheEventsExtractor.extract(model.getCodeCacheEvents());

        AnalysisReport report = AnalysisReport.builder()
            .parserInfo(parserInfo)
            .compilationTimeline(timeline)
            .codeCacheEvents(codeCacheEvents)
            .build();

        return new Built(report, methods);
    }

    private static ParseDiagnostics createParseDiagnostics(JitWatchEventSnapshot events) {
        return new ParseDiagnostics(events.parseErrors(), events.warnings(), events.messages());
    }

    private static SessionMetadata createSessionMetadata(ParsedSession parsedSession) {
        return new SessionMetadata(parsedSession.logDisplayName(), parsedSession.format());
    }

    public record Built(AnalysisReport report, CompiledMethodsInfo compiledMethods) {
    }
}

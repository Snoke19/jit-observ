package com.observe.infrastructure.jitlog.parser;

import com.chrisnewland.jitwatch.core.JITWatchConfig;
import com.chrisnewland.jitwatch.model.IReadOnlyJITDataModel;
import com.chrisnewland.jitwatch.parser.ILogParser;
import com.observe.domain.compiled_methods.model.CompiledMethodsInfo;
import com.observe.domain.jitlog.extract.cache.CodeCacheEventInfo;
import com.observe.domain.jitlog.extract.compilation_timeline.CompilationTimelineEvent;
import com.observe.domain.jitlog.extract.info.ParserInfo;
import com.observe.domain.jitlog.parser.AnalysisReport;
import com.observe.infrastructure.jitlog.extract.cache.CodeCacheEventsExtractor;
import com.observe.infrastructure.jitlog.extract.compilation_timeline.CompilationTimelineExtractor;
import com.observe.infrastructure.jitlog.extract.info.ParserInfoExtractor;
import com.observe.infrastructure.jitlog.extract.info.records.ClasspathInfo;
import com.observe.infrastructure.jitlog.extract.info.records.ParseDiagnostics;
import com.observe.infrastructure.jitlog.extract.info.records.ParserInfoContext;
import com.observe.infrastructure.jitlog.extract.info.records.SessionMetadata;
import com.observe.infrastructure.jitlog.extract.methods.CompiledMethodsExtractor;
import com.observe.infrastructure.jitlog.parser.execution.JitWatchEventSnapshot;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import java.util.ArrayList;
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

        CompiledMethodsExtractor methodsExtractor = new CompiledMethodsExtractor(model, effectiveClassLocations);
        CompiledMethodsInfo methods = methodsExtractor.extract();

        JitWatchEventSnapshot events = parsedSession.results().events();

        List<String> classpathWarnings = new ArrayList<>(parsedSession.results().locations().warnings());
        classpathWarnings.addAll(methodsExtractor.warnings());

        ParserInfo parserInfo = new ParserInfoExtractor(
            new ParserInfoContext(
                parsedSession.results().logFile(),
                parser,
                parsedSession.parseCompleted(),
                new SessionMetadata(parsedSession.logDisplayName(), parsedSession.format()),
                new ClasspathInfo(parsedSession.results().locations().classLocations(), classpathWarnings),
                new ParseDiagnostics(events.parseErrors(), events.warnings(), events.messages())
            )
        ).extract();

        List<CompilationTimelineEvent> timeline = new CompilationTimelineExtractor(events, methods).extract();
        List<CodeCacheEventInfo> codeCacheEvents = new CodeCacheEventsExtractor(model.getCodeCacheEvents()).extract();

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

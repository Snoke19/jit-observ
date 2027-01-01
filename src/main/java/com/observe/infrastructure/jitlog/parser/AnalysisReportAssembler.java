package com.observe.infrastructure.jitlog.parser;

import com.chrisnewland.jitwatch.model.IReadOnlyJITDataModel;
import com.chrisnewland.jitwatch.parser.ILogParser;
import com.observe.domain.compiled_methods.model.CompiledMethodsInfo;
import com.observe.domain.jitlog.AnalysisReport;
import com.observe.domain.jitlog.CodeCacheEvent;
import com.observe.domain.jitlog.CompilationTimelineEvent;
import com.observe.domain.jitlog.ParserInfo;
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
public final class AnalysisReportAssembler {

    public static AnalysisOutcome assemble(ParsedSession parsedSession) {
        Objects.requireNonNull(parsedSession, "parsedSession");

        ILogParser parser = parsedSession.parserOutputs().parser();
        IReadOnlyJITDataModel jitModel = Objects.requireNonNull(parser.getModel(), "parser model");
        CompiledMethodsInfo compiledMethods = CompiledMethodsExtractor.extract(jitModel);
        JitWatchEventSnapshot eventSnapshot = parsedSession.parserOutputs().eventSnapshot();

        ParserInfoContext context = new ParserInfoContext(
            parser,
            parsedSession.parseCompleted(),
            createSessionMetadata(parsedSession),
            parsedSession.parserOutputs().locations(),
            createParseDiagnostics(eventSnapshot),
            parsedSession.parserOutputs().jvmLogHeader()
        );
        ParserInfo parserInfo = ParserInfoExtractor.extract(context);

        List<CompilationTimelineEvent> compilationTimeline = CompilationTimelineExtractor.extract(eventSnapshot, compiledMethods);
        List<CodeCacheEvent> codeCacheEvents = CodeCacheEventsExtractor.extract(jitModel.getCodeCacheEvents());

        AnalysisReport report = AnalysisReport.builder()
            .parserInfo(parserInfo)
            .compilationTimeline(compilationTimeline)
            .codeCacheEvents(codeCacheEvents)
            .build();

        return new AnalysisOutcome(report, compiledMethods);
    }

    private static ParseDiagnostics createParseDiagnostics(JitWatchEventSnapshot events) {
        return new ParseDiagnostics(events.parseErrors(), events.warnings(), events.messages());
    }

    private static SessionMetadata createSessionMetadata(ParsedSession parsedSession) {
        return new SessionMetadata(parsedSession.logDisplayName(), parsedSession.format());
    }

    public record AnalysisOutcome(AnalysisReport report, CompiledMethodsInfo compiledMethods) {
    }
}

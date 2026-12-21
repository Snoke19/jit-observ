package com.observe.domain.jitlog.extract;

import com.chrisnewland.jitwatch.model.CodeCacheEvent;
import com.chrisnewland.jitwatch.model.IReadOnlyJITDataModel;
import com.chrisnewland.jitwatch.parser.ILogParser;
import com.observe.domain.analysis.report.codecache.CodeCacheEventInfo;

import java.util.Comparator;
import java.util.List;
import java.util.Objects;

public final class CodeCacheEventsExtractor {

    private static final double MILLIS_PER_SECOND = 1_000.0;

    private final IReadOnlyJITDataModel model;

    public CodeCacheEventsExtractor(ILogParser parser) {
        ILogParser source = Objects.requireNonNull(parser, "parser");
        this.model = Objects.requireNonNull(source.getModel(), "parser model");
    }

    public List<CodeCacheEventInfo> extract() {
        List<CodeCacheEvent> events = model.getCodeCacheEvents();

        if (events == null || events.isEmpty()) {
            return List.of();
        }

        return events.stream()
            .filter(Objects::nonNull)
            .filter(event -> event.getEventType() != null)
            .sorted(Comparator.comparingLong(CodeCacheEvent::getStamp))
            .map(this::toInfo)
            .toList();
    }

    private CodeCacheEventInfo toInfo(CodeCacheEvent event) {
        return new CodeCacheEventInfo(
            CodeCacheEventInfo.Type.valueOf(event.getEventType().name()),
            event.getStamp() / MILLIS_PER_SECOND,
            event.getFreeCodeCache(),
            event.getNativeCodeSize()
        );
    }
}

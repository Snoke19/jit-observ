package com.observe.domain.jitlog.extract.cache;

import com.chrisnewland.jitwatch.model.CodeCacheEvent;
import com.chrisnewland.jitwatch.model.IReadOnlyJITDataModel;
import com.observe.domain.jitlog.extract.Extractor;
import com.observe.domain.jitlog.parser.ParsedSession;

import java.util.Comparator;
import java.util.List;
import java.util.Objects;

public final class CodeCacheEventsExtractor implements Extractor<List<CodeCacheEventInfo>> {

    private final IReadOnlyJITDataModel model;

    public CodeCacheEventsExtractor(ParsedSession parsedSession) {
        ParsedSession session = Objects.requireNonNull(parsedSession, "parsedSession");
        this.model = Objects.requireNonNull(session.parser().getModel(), "parser model");
    }

    @Override
    public List<CodeCacheEventInfo> extract() {
        List<CodeCacheEvent> events = model.getCodeCacheEvents();
        if (events == null || events.isEmpty()) return List.of();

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
            event.getStamp(),
            event.getFreeCodeCache()
        );
    }
}

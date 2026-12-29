package com.observe.infrastructure.jitlog.extract.compilation_timeline;

import com.chrisnewland.jitwatch.model.JITEvent;
import com.observe.domain.compiled_methods.model.CompilationKind;
import com.observe.domain.compiled_methods.model.CompiledMethodsInfo;
import com.observe.domain.compiled_methods.model.Compiler;
import com.observe.domain.compiled_methods.model.Level;
import com.observe.domain.jitlog.extract.compilation_timeline.CompilationTimelineEvent;
import com.observe.infrastructure.jitlog.extract.TagNumbers;
import com.observe.infrastructure.jitlog.extract.TagStamps;
import com.observe.infrastructure.jitlog.extract.TagStrings;
import com.observe.infrastructure.jitlog.extract.TimelineEventTypes;
import com.observe.infrastructure.jitlog.parser.execution.JitWatchEventSnapshot;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

import static com.chrisnewland.jitwatch.core.JITWatchConstants.*;

@RequiredArgsConstructor
public final class CompilationTimelineExtractor {

    @NonNull
    private final JitWatchEventSnapshot events;

    private final CompiledMethodsInfo methods;

    private static Level explicitLevel(Map<String, String> attributes) {
        return Level.fromValue(TagNumbers.intAttribute(attributes, ATTR_LEVEL)).orElse(null);
    }

    public List<CompilationTimelineEvent> extract() {
        List<JITEvent> jitEvents = events.jitEvents();
        if (jitEvents == null || jitEvents.isEmpty()) return List.of();

        List<PendingEvent> pending = collectPending(jitEvents);
        pending.sort(Comparator.comparingDouble(PendingEvent::timestampMillis)
            .thenComparingInt(PendingEvent::originalIndex));

        return mapEvents(pending);
    }

    private List<PendingEvent> collectPending(List<JITEvent> jitEvents) {
        List<PendingEvent> pending = new ArrayList<>(jitEvents.size());

        for (int i = 0; i < jitEvents.size(); i++) {
            PendingEvent event = pendingEvent(i, jitEvents.get(i));
            if (event != null) {
                pending.add(event);
            }
        }

        return pending;
    }

    private List<CompilationTimelineEvent> mapEvents(List<PendingEvent> pending) {
        MethodReferenceResolver methodRefs = new MethodReferenceResolver(methods);
        List<CompilationTimelineEvent> result = new ArrayList<>(pending.size());

        for (PendingEvent item : pending) {
            CompilationTimelineEvent.MethodRef method = methodRefs.resolve(item.event().getEventMember());
            result.add(toTimelineEvent(item, method));
        }

        return List.copyOf(result);
    }

    private PendingEvent pendingEvent(int index, JITEvent event) {
        if (event == null) {
            return null;
        }

        CompilationTimelineEvent.Type type = TimelineEventTypes.from(event.getEventType());
        if (type == null) {
            return null;
        }

        JitWatchEventSnapshot.CapturedTag capturedTag = events.capturedTagFor(event);
        Map<String, String> attributes = capturedTag == null ? Map.of() : capturedTag.attributes();

        Double stamped = TagStamps.stampMillis(attributes);
        double timestamp = stamped != null ? stamped : (double) event.getStamp();

        return new PendingEvent(index, event, type, timestamp, attributes);
    }

    private CompilationTimelineEvent toTimelineEvent(PendingEvent event, CompilationTimelineEvent.MethodRef method) {
        Map<String, String> attributes = event.attributes();

        return CompilationTimelineEvent.builder()
            .type(event.type())
            .timestampMillis(event.timestampMillis())
            .compileId(TagStrings.stringAttribute(attributes, ATTR_COMPILE_ID))
            .method(method)
            .compiler(Compiler.classify(TagStrings.stringAttribute(attributes, ATTR_COMPILER)))
            .compilationKind(CompilationKind.from(TagStrings.stringAttribute(attributes, ATTR_COMPILE_KIND)))
            .level(explicitLevel(attributes))
            .build();
    }

    private record PendingEvent(int originalIndex,
                                JITEvent event,
                                CompilationTimelineEvent.Type type,
                                double timestampMillis,
                                Map<String, String> attributes) {
    }
}

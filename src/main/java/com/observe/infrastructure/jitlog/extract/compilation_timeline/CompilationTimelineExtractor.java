package com.observe.infrastructure.jitlog.extract.compilation_timeline;

import com.chrisnewland.jitwatch.model.JITEvent;
import com.observe.domain.compiled_methods.model.CompilationKind;
import com.observe.domain.compiled_methods.model.CompiledMethodsInfo;
import com.observe.domain.compiled_methods.model.Compiler;
import com.observe.domain.compiled_methods.model.Level;
import com.observe.infrastructure.jitlog.extract.TagNumbers;
import com.observe.infrastructure.jitlog.extract.TagStamps;
import com.observe.infrastructure.jitlog.extract.TagStrings;
import com.observe.infrastructure.jitlog.extract.TimelineEventTypes;
import com.observe.infrastructure.jitlog.parser.execution.JitWatchEventSnapshot;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

import static com.chrisnewland.jitwatch.core.JITWatchConstants.*;

@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class CompilationTimelineExtractor {

    private static Level explicitLevel(Map<String, String> attributes) {
        return Level.fromValue(TagNumbers.intAttribute(attributes, ATTR_LEVEL)).orElse(null);
    }

    public static List<CompilationTimelineEvent> extract(JitWatchEventSnapshot events, CompiledMethodsInfo methods) {
        List<JITEvent> jitEvents = events.jitEvents();
        if (jitEvents == null || jitEvents.isEmpty()) return List.of();

        List<PendingEvent> pending = collectPending(jitEvents, events);
        pending.sort(Comparator.comparingDouble(PendingEvent::timestampMillis)
            .thenComparingInt(PendingEvent::originalIndex));

        return mapEvents(pending, methods);
    }

    private static List<PendingEvent> collectPending(List<JITEvent> jitEvents, JitWatchEventSnapshot events) {
        List<PendingEvent> pending = new ArrayList<>(jitEvents.size());

        for (int i = 0; i < jitEvents.size(); i++) {
            PendingEvent event = pendingEvent(i, events, jitEvents.get(i));
            if (event != null) {
                pending.add(event);
            }
        }

        return pending;
    }

    private static List<CompilationTimelineEvent> mapEvents(List<PendingEvent> pending, CompiledMethodsInfo methods) {
        MethodReferenceResolver methodRefs = new MethodReferenceResolver(methods);
        List<CompilationTimelineEvent> result = new ArrayList<>(pending.size());

        for (PendingEvent item : pending) {
            CompilationTimelineEvent.MethodRef method = methodRefs.resolve(item.event().getEventMember());
            result.add(toTimelineEvent(item, method));
        }

        return List.copyOf(result);
    }

    private static PendingEvent pendingEvent(int index, JitWatchEventSnapshot events, JITEvent event) {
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

    private static CompilationTimelineEvent toTimelineEvent(PendingEvent event, CompilationTimelineEvent.MethodRef method) {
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

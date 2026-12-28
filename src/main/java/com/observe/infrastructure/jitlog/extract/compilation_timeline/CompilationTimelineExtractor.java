package com.observe.infrastructure.jitlog.extract.compilation_timeline;

import com.chrisnewland.jitwatch.model.Compilation;
import com.chrisnewland.jitwatch.model.EventType;
import com.chrisnewland.jitwatch.model.JITEvent;
import com.chrisnewland.jitwatch.model.Tag;
import com.observe.domain.compiled_methods.model.CompilationKind;
import com.observe.domain.compiled_methods.model.CompiledMethodsInfo;
import com.observe.domain.compiled_methods.model.Compiler;
import com.observe.domain.compiled_methods.model.Level;
import com.observe.domain.jitlog.extract.compilation_timeline.CompilationTimelineEvent;
import com.observe.infrastructure.jitlog.extract.TagNumbers;
import com.observe.infrastructure.jitlog.extract.TagStamps;
import com.observe.infrastructure.jitlog.extract.TagStrings;
import com.observe.infrastructure.jitlog.parser.execution.JitWatchEventSnapshot;

import java.util.*;

import static com.chrisnewland.jitwatch.core.JITWatchConstants.*;

public final class CompilationTimelineExtractor {

    private final JitWatchEventSnapshot events;
    private final CompiledMethodsInfo methods;

    public CompilationTimelineExtractor(JitWatchEventSnapshot events, CompiledMethodsInfo methods) {
        this.events = Objects.requireNonNull(events, "events");
        this.methods = methods;
    }

    private static CompilationTimelineEvent fromStage(CompilationTimelineEvent.Type type,
                                                      JitWatchEventSnapshot.Stage stage,
                                                      double timestamp,
                                                      CompilationTimelineEvent.MethodRef method) {
        Map<String, String> attributes = stage.attributes();
        return CompilationTimelineEvent.builder()
            .type(type)
            .timestampMillis(timestamp)
            .compileId(TagStrings.stringAttribute(attributes, ATTR_COMPILE_ID))
            .method(method)
            .compiler(Compiler.classify(TagStrings.stringAttribute(attributes, ATTR_COMPILER)))
            .compilationKind(CompilationKind.from(TagStrings.stringAttribute(attributes, ATTR_COMPILE_KIND)))
            .level(explicitLevel(attributes))
            .build();
    }

    private static double timestampMillis(CompilationTimelineEvent.Type type, JITEvent event, Compilation compilation) {
        Double stamped = TagStamps.stampMillis(CompilationIndex.ownStageTag(type, compilation));

        return stamped == null ? event.getStamp() : stamped;
    }

    private static CompilationTimelineEvent toTimelineEvent(CompilationTimelineEvent.Type type,
                                                            Compilation compilation,
                                                            double timestampMillis,
                                                            CompilationTimelineEvent.MethodRef method) {
        Tag stage = CompilationIndex.ownStageTag(type, compilation);

        return CompilationTimelineEvent.builder()
            .type(type)
            .timestampMillis(timestampMillis)
            .compileId(compilation == null ? null : compilation.getCompileID())
            .method(method)
            .compiler(Compiler.classify(TagStrings.string(stage, ATTR_COMPILER)))
            .compilationKind(CompilationKind.from(TagStrings.string(stage, ATTR_COMPILE_KIND)))
            .level(explicitLevel(stage == null ? null : stage.getAttributes()))
            .build();
    }

    private static CompilationTimelineEvent.Type timelineType(EventType eventType) {
        if (eventType == null) return null;

        return switch (eventType) {
            case QUEUE -> CompilationTimelineEvent.Type.QUEUE;
            case NMETHOD_C1,
                 NMETHOD_C2,
                 NMETHOD_C2N,
                 NMETHOD_J9,
                 NMETHOD_ZING,
                 NMETHOD_FALCON,
                 NMETHOD_JVMCI -> CompilationTimelineEvent.Type.NMETHOD;
            case TASK -> null;
        };
    }

    private static Level explicitLevel(Map<String, String> attributes) {
        return Level.fromValue(TagNumbers.intAttribute(attributes, ATTR_LEVEL)).orElse(null);
    }

    public List<CompilationTimelineEvent> extract() {
        List<JITEvent> jitEvents = events.jitEvents();
        if (jitEvents == null || jitEvents.isEmpty()) return List.of();

        List<PendingEvent> pending = collectPending(jitEvents);
        pending.sort(Comparator.comparingDouble(PendingEvent::timestampMillis).thenComparingInt(PendingEvent::originalIndex));

        return mapEvents(pending);
    }

    private static CompilationTimelineEvent toTimelineEvent(PendingEvent event, CompilationTimelineEvent.MethodRef method) {
        if (event.stage() != null) {
            return fromStage(event.type(), event.stage(), event.timestampMillis(), method);
        }
        return toTimelineEvent(event.type(), event.compilation(), event.timestampMillis(), method);
    }

    private List<PendingEvent> collectPending(List<JITEvent> jitEvents) {
        CompilationIndex compilations = new CompilationIndex();

        indexFallbackEvents(jitEvents, compilations);
        List<PendingEvent> pending = new ArrayList<>(jitEvents.size());

        for (int i = 0; i < jitEvents.size(); i++) {
            PendingEvent event = pendingEvent(i, jitEvents.get(i), compilations);
            if (event != null) pending.add(event);
        }

        return pending;
    }

    private void indexFallbackEvents(List<JITEvent> jitEvents, CompilationIndex compilations) {
        for (JITEvent event : jitEvents) {
            if (event == null) continue;
            CompilationTimelineEvent.Type type = timelineType(event.getEventType());

            if (type == null || events.stageFor(event) != null) continue;
            compilations.recordEvent(event.getEventMember(), event.getStamp(), type);
        }
    }

    private PendingEvent pendingEvent(int index, JITEvent event, CompilationIndex compilations) {
        if (event == null) return null;

        CompilationTimelineEvent.Type type = timelineType(event.getEventType());
        if (type == null) return null;

        JitWatchEventSnapshot.Stage stage = events.stageFor(event);
        Compilation compilation = stage == null ? compilations.claim(event.getEventMember(), event.getStamp(), type) : null;
        double timestamp = stage != null && stage.timestampMillis() != null
            ? stage.timestampMillis()
            : timestampMillis(type, event, compilation);

        return new PendingEvent(index, event, type, compilation, stage, timestamp);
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

    private record PendingEvent(
        int originalIndex,
        JITEvent event,
        CompilationTimelineEvent.Type type,
        Compilation compilation,
        JitWatchEventSnapshot.Stage stage,
        double timestampMillis
    ) {
    }
}

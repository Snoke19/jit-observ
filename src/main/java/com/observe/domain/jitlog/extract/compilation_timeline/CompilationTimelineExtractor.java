package com.observe.domain.jitlog.extract.compilation_timeline;

import com.chrisnewland.jitwatch.model.*;
import com.observe.domain.compiled_methods.model.*;
import com.observe.domain.compiled_methods.model.Compiler;
import com.observe.domain.jitlog.extract.Extractor;
import com.observe.domain.jitlog.extract.TagValues;
import com.observe.domain.jitlog.parser.ParsedSession;
import com.observe.domain.jitlog.parser.execution.JitWatchEventCollector;

import java.util.*;

import static com.chrisnewland.jitwatch.core.JITWatchConstants.*;

public final class CompilationTimelineExtractor implements Extractor<List<CompilationTimelineEvent>> {

    private final JitWatchEventCollector collected;
    private final CompiledMethodsInfo methods;

    public CompilationTimelineExtractor(ParsedSession session, CompiledMethodsInfo methods) {
        this.collected = Objects.requireNonNull(session, "session").collected();
        this.methods = methods;
    }

    private static CompilationTimelineEvent fromStage(CompilationTimelineEvent.Type type,
                                                      JitWatchEventCollector.Stage stage,
                                                      double timestamp,
                                                      CompilationTimelineEvent.MethodRef method) {
        Map<String, String> attributes = stage.attributes();
        return CompilationTimelineEvent.builder()
            .type(type)
            .timestampMillis(timestamp)
            .compileId(TagValues.stringAttribute(attributes, ATTR_COMPILE_ID))
            .method(method)
            .compiler(Compiler.classify(TagValues.stringAttribute(attributes, ATTR_COMPILER)))
            .compilationKind(CompilationKind.from(TagValues.stringAttribute(attributes, ATTR_COMPILE_KIND)))
            .level(explicitLevel(attributes))
            .build();
    }

    @Override
    public List<CompilationTimelineEvent> extract() {
        List<JITEvent> jitEvents = collected.jitEvents();

        if (jitEvents == null || jitEvents.isEmpty()) return List.of();

        MethodRefs methodRefs = new MethodRefs(methods);
        CompilationIndex compilations = new CompilationIndex();

        for (JITEvent event : jitEvents) {
            if (event != null) {
                CompilationTimelineEvent.Type type = timelineType(event.getEventType());
                if (type != null && collected.stageFor(event) == null) {
                    compilations.recordEvent(event.getEventMember(), event.getStamp(), type);
                }
            }
        }
        List<PendingEvent> pending = new ArrayList<>(jitEvents.size());

        for (int i = 0; i < jitEvents.size(); i++) {
            JITEvent event = jitEvents.get(i);
            if (event == null) continue;

            CompilationTimelineEvent.Type type = timelineType(event.getEventType());
            if (type == null) continue;

            JitWatchEventCollector.Stage stage = collected.stageFor(event);
            Compilation compilation = stage == null ? compilations.claim(event.getEventMember(), event.getStamp(), type) : null;
            double timestamp = stage != null && stage.timestampMillis() != null ? stage.timestampMillis() : timestampMillis(type, event, compilation);

            pending.add(new PendingEvent(i, event, type, compilation, stage, timestamp));
        }

        pending.sort(Comparator
            .comparingDouble(PendingEvent::timestampMillis)
            .thenComparingInt(PendingEvent::originalIndex));

        List<CompilationTimelineEvent> result = new ArrayList<>(pending.size());

        for (PendingEvent item : pending) {
            CompilationTimelineEvent.MethodRef method = methodRefs.resolve(item.event().getEventMember());
            result.add(item.stage() != null ?
                fromStage(item.type(), item.stage(), item.timestampMillis(), method) :
                toTimelineEvent(item.type(), item.compilation(), item.timestampMillis(), method)
            );
        }

        return List.copyOf(result);
    }

    private static double timestampMillis(CompilationTimelineEvent.Type type, JITEvent event, Compilation compilation) {
        Double stamped = TagValues.stampMillis(ownStageTag(type, compilation));

        return stamped == null ? event.getStamp() : stamped;
    }

    private static CompilationTimelineEvent toTimelineEvent(CompilationTimelineEvent.Type type,
                                                            Compilation compilation,
                                                            double timestampMillis,
                                                            CompilationTimelineEvent.MethodRef method) {
        Tag stage = ownStageTag(type, compilation);

        return CompilationTimelineEvent.builder()
            .type(type)
            .timestampMillis(timestampMillis)
            .compileId(compilation == null ? null : compilation.getCompileID())
            .method(method)
            .compiler(Compiler.classify(TagValues.string(stage, ATTR_COMPILER)))
            .compilationKind(CompilationKind.from(TagValues.string(stage, ATTR_COMPILE_KIND)))
            .level(explicitLevel(stage == null ? null : stage.getAttributes()))
            .build();
    }

    private static Tag ownStageTag(CompilationTimelineEvent.Type type, Compilation compilation) {
        if (compilation == null) return null;

        return type == CompilationTimelineEvent.Type.QUEUE ?
            compilation.getTagTaskQueued() : compilation.getTagNMethod();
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
        return Level.fromValue(TagValues.intAttribute(attributes, ATTR_LEVEL)).orElse(null);
    }

    private record PendingEvent(
        int originalIndex,
        JITEvent event,
        CompilationTimelineEvent.Type type,
        Compilation compilation,
        JitWatchEventCollector.Stage stage,
        double timestampMillis
    ) {
    }

    private static final class MethodRefs {

        private final Map<MethodKey, CompilationTimelineEvent.MethodRef> refsBySignature;
        private final Map<IMetaMember, Optional<CompilationTimelineEvent.MethodRef>> refsByMember = new IdentityHashMap<>();

        private MethodRefs(CompiledMethodsInfo methods) {
            Map<MethodKey, CompilationTimelineEvent.MethodRef> index = new HashMap<>();
            if (methods != null) {
                for (CompiledMethodInfo method : methods.getMethods()) {
                    if (method == null) continue;

                    String[] parameterTypes = method.getParamTypeNames();
                    MethodKey key = new MethodKey(
                        method.getClassSignature(),
                        method.getMemberName(),
                        method.getReturnTypeName(),
                        copyOf(parameterTypes)
                    );

                    index.putIfAbsent(key, CompilationTimelineEvent.MethodRef.builder()
                        .methodId(method.getMethodId())
                        .methodName(method.getMemberName())
                        .signature(method.getClassSignature())
                        .returnTypeName(method.getReturnTypeName())
                        .paramTypeNames(method.getParamTypeNames())
                        .build());
                }
            }
            this.refsBySignature = index;
        }

        private CompilationTimelineEvent.MethodRef resolve(IMetaMember member) {
            if (member == null || refsBySignature.isEmpty()) return null;

            return refsByMember.computeIfAbsent(member, this::lookup).orElse(null);
        }

        private static List<String> copyOf(String[] parameterTypes) {
            return parameterTypes == null ? List.of() : Collections.unmodifiableList(new ArrayList<>(Arrays.asList(parameterTypes)));
        }

        private Optional<CompilationTimelineEvent.MethodRef> lookup(IMetaMember member) {
            try {
                String className = member.getMetaClass() == null ? null : member.getMetaClass().getFullyQualifiedName();
                String[] parameterTypes = member.getParamTypeNames();

                MethodKey key = new MethodKey(
                    className,
                    member.getMemberName(),
                    member.getReturnTypeName(),
                    copyOf(parameterTypes)
                );

                return Optional.ofNullable(refsBySignature.get(key));
            } catch (RuntimeException unresolvedMember) {
                return Optional.empty();
            }
        }

        private record MethodKey(
            String className,
            String memberName,
            String returnType,
            List<String> parameterTypes
        ) {
        }
    }

    private static final class CompilationIndex {

        private final Map<CompilationTimelineEvent.Type, Map<IMetaMember, Map<Long, List<Compilation>>>> byStampByType =
            new EnumMap<>(CompilationTimelineEvent.Type.class);
        private final Map<CompilationTimelineEvent.Type, Map<IMetaMember, Map<Long, Integer>>> eventCounts =
            new EnumMap<>(CompilationTimelineEvent.Type.class);

        private CompilationIndex() {
            for (CompilationTimelineEvent.Type type : CompilationTimelineEvent.Type.values()) {
                byStampByType.put(type, new IdentityHashMap<>());
                eventCounts.put(type, new IdentityHashMap<>());
            }
        }

        private static Map<Long, List<Compilation>> indexOf(IMetaMember member, CompilationTimelineEvent.Type type) {
            Map<Long, List<Compilation>> index = new HashMap<>();

            for (Compilation compilation : compilationsOf(member)) {
                if (compilation == null) continue;

                Double stamp = TagValues.stampMillis(ownStageTag(type, compilation));
                if (stamp == null) continue;

                index.computeIfAbsent(stamp.longValue(), ignored -> new ArrayList<>()).add(compilation);
            }

            return index;
        }

        private void recordEvent(IMetaMember member, long stamp, CompilationTimelineEvent.Type type) {
            if (member != null) {
                eventCounts.get(type).computeIfAbsent(member, ignored -> new HashMap<>()).merge(stamp, 1, Integer::sum);
            }
        }

        private static List<Compilation> compilationsOf(IMetaMember member) {
            try {
                List<Compilation> compilations = member.getCompilations();
                return compilations == null ? List.of() : compilations;
            } catch (RuntimeException unresolvedMember) {
                return List.of();
            }
        }

        private Compilation claim(IMetaMember member, long stamp, CompilationTimelineEvent.Type type) {
            if (member == null) return null;

            Map<Long, List<Compilation>> byStamp = byStampByType.get(type).computeIfAbsent(member, m -> indexOf(m, type));

            List<Compilation> candidates = byStamp.get(stamp);
            Map<Long, Integer> counts = eventCounts.get(type).get(member);

            return candidates != null &&
                candidates.size() == 1 &&
                counts != null &&
                counts.getOrDefault(stamp, 0) == 1 ? candidates.get(0) : null;
        }
    }
}

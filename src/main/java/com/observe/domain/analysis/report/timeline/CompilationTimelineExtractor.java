package com.observe.domain.analysis.report.timeline;

import com.chrisnewland.jitwatch.model.*;
import com.observe.domain.analysis.model.CompilationTimelineEvent;
import com.observe.domain.analysis.model.methods.*;
import com.observe.domain.analysis.model.methods.Compiler;
import com.observe.domain.analysis.report.methods.TagValues;

import java.util.*;

import static com.chrisnewland.jitwatch.core.JITWatchConstants.*;

public final class CompilationTimelineExtractor {

    private CompilationTimelineExtractor() {
    }

    public static List<CompilationTimelineEvent> extract(List<JITEvent> jitEvents, CompiledMethodsInfo compiledMethodsInfo) {
        if (jitEvents == null || jitEvents.isEmpty()) return List.of();

        MethodRefs methodRefs = new MethodRefs(compiledMethodsInfo);
        CompilationIndex compilations = new CompilationIndex();
        List<PendingEvent> pending = new ArrayList<>(jitEvents.size());

        for (int i = 0; i < jitEvents.size(); i++) {
            JITEvent event = jitEvents.get(i);
            if (event == null) continue;

            CompilationTimelineEvent.Type type = timelineType(event.getEventType());
            if (type == null) continue;

            Compilation compilation = compilations.claim(event.getEventMember(), event.getStamp(), type);

            pending.add(new PendingEvent(i, event, type, compilation, timestampSeconds(type, event, compilation)));
        }

        pending.sort(Comparator
            .comparingDouble(PendingEvent::timestampSeconds)
            .thenComparingInt(PendingEvent::originalIndex));

        List<CompilationTimelineEvent> result = new ArrayList<>(pending.size());
        for (PendingEvent item : pending) {
            result.add(toTimelineEvent(
                item.type(),
                item.compilation(),
                item.timestampSeconds(),
                methodRefs.resolve(item.event().getEventMember())
            ));
        }

        return List.copyOf(result);
    }

    private static double timestampSeconds(CompilationTimelineEvent.Type type, JITEvent event, Compilation compilation) {
        Double stamped = TagValues.stampSeconds(ownStageTag(type, compilation));

        return stamped == null ? event.getStamp() / 1_000.0 : stamped;
    }

    private static CompilationTimelineEvent toTimelineEvent(CompilationTimelineEvent.Type type,
                                                            Compilation compilation,
                                                            double timestampSeconds,
                                                            CompilationTimelineEvent.MethodRef method) {
        Tag stage = ownStageTag(type, compilation);

        return CompilationTimelineEvent.builder()
            .type(type)
            .timestampSeconds(timestampSeconds)
            .compileId(compilation == null ? null : compilation.getCompileID())
            .method(method)
            .compiler(Compiler.classify(TagValues.string(stage, ATTR_COMPILER)))
            .compilationKind(CompilationKind.from(TagValues.string(stage, ATTR_COMPILE_KIND)))
            .level(explicitLevel(stage))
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

    private static Level explicitLevel(Tag tag) {
        Integer value = TagValues.intValue(tag, ATTR_LEVEL);

        return value == null ? null : Level.fromValue(value).orElse(null);
    }

    private record PendingEvent(
        int originalIndex,
        JITEvent event,
        CompilationTimelineEvent.Type type,
        Compilation compilation,
        double timestampSeconds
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
                        .name(displayName(method))
                        .build());
                }
            }
            this.refsBySignature = index;
        }

        private static String displayName(CompiledMethodInfo method) {
            String memberName = method.getMemberName();
            String classSignature = method.getClassSignature();

            if (memberName == null || memberName.isBlank()) return classSignature;

            String qualified = classSignature == null || classSignature.isBlank() ?
                memberName : classSignature + "." + memberName;

            String[] parameterTypes = method.getParamTypeNames();
            String withParams = parameterTypes == null ?
                qualified : qualified + "(" + String.join(", ", parameterTypes) + ")";

            String returnType = method.getReturnTypeName();
            return returnType == null || returnType.isBlank() ?
                withParams : returnType + " " + withParams;
        }

        private CompilationTimelineEvent.MethodRef resolve(IMetaMember member) {
            if (member == null || refsBySignature.isEmpty()) return null;

            return refsByMember.computeIfAbsent(member, this::lookup).orElse(null);
        }

        private static List<String> copyOf(String[] parameterTypes) {
            return parameterTypes == null ? List.of() : List.copyOf(Arrays.asList(parameterTypes));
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
        private final Map<CompilationTimelineEvent.Type, Set<Compilation>> consumedByType =
            new EnumMap<>(CompilationTimelineEvent.Type.class);

        private CompilationIndex() {
            for (CompilationTimelineEvent.Type type : CompilationTimelineEvent.Type.values()) {
                byStampByType.put(type, new IdentityHashMap<>());
                consumedByType.put(type, identitySet());
            }
        }

        private static Set<Compilation> identitySet() {
            return Collections.newSetFromMap(new IdentityHashMap<>());
        }

        private static Map<Long, List<Compilation>> indexOf(IMetaMember member, CompilationTimelineEvent.Type type) {
            Map<Long, List<Compilation>> index = new HashMap<>();

            for (Compilation compilation : compilationsOf(member)) {
                if (compilation == null || ownStageTag(type, compilation) == null) continue;

                index.computeIfAbsent(ownStamp(type, compilation), ignored -> new ArrayList<>()).add(compilation);
            }

            return index;
        }

        private static long ownStamp(CompilationTimelineEvent.Type type, Compilation compilation) {
            return type == CompilationTimelineEvent.Type.QUEUE ?
                compilation.getStampTaskQueued() : compilation.getStampNMethodEmitted();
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
            if (candidates == null) return null;

            Set<Compilation> consumed = consumedByType.get(type);
            for (Compilation compilation : candidates) {
                if (consumed.add(compilation)) {
                    return compilation;
                }
            }

            return null;
        }
    }
}
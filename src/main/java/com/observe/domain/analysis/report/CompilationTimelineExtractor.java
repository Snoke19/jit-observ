package com.observe.domain.analysis.report;

import com.chrisnewland.jitwatch.model.*;
import com.observe.domain.analysis.model.CompilationTimelineEvent;
import com.observe.domain.analysis.model.methods.*;
import com.observe.domain.analysis.model.methods.Compiler;
import com.observe.domain.analysis.report.methods.TagValues;

import java.util.*;

import static com.chrisnewland.jitwatch.core.JITWatchConstants.*;

/**
 * Extracts JITWatch's listener events into the compact session-level timeline.
 * JITWatch remains the parser and source of event ordering/timestamps; this
 * class only projects its QUEUE and NMETHOD events into the report model.
 *
 * <p>Each event reads its metadata from its own lifecycle tag first, then from
 * the other stages of the same compilation as a fallback: QUEUE prefers
 * {@code task_queued}, NMETHOD prefers {@code nmethod}; the remaining stage
 * tags (and finally the compilation's derived values) only fill gaps. This
 * means a queue event never blindly copies metadata that is only known after
 * the nmethod was emitted, and missing values stay null. Compile id, compiler,
 * kind, level and OSR BCI follow that same precedence. OSR BCI is emitted only
 * for compilations identified as OSR.</p>
 */
public final class CompilationTimelineExtractor {

    private CompilationTimelineExtractor() {
    }

    public static List<CompilationTimelineEvent> extract(List<JITEvent> jitEvents, CompiledMethodsInfo compiledMethodsInfo) {
        if (jitEvents == null || jitEvents.isEmpty()) {
            return List.of();
        }

        List<IndexedEvent> ordered = new ArrayList<>(jitEvents.size());
        for (int i = 0; i < jitEvents.size(); i++) {
            JITEvent event = jitEvents.get(i);
            if (event != null && timelineType(event.getEventType()) != null) {
                ordered.add(new IndexedEvent(i, event));
            }
        }

        if (ordered.isEmpty()) {
            return List.of();
        }

        // The callback order is normally chronological and is kept for mapping
        // events to compilations; the final order comes from precise timestamps.
        MethodIds methodIds = new MethodIds(compiledMethodsInfo);
        CompilationIndex compilations = new CompilationIndex();
        Set<Compilation> consumedQueues = identitySet();
        Set<Compilation> consumedNmethods = identitySet();
        List<PendingEvent> pending = new ArrayList<>(ordered.size());

        // Map events to their compilation in callback order first: JITWatch's
        // event and compilation stamps are second-resolution, so each second's
        // events are resolved in the same order the tags were parsed.
        for (IndexedEvent indexed : ordered) {
            JITEvent event = indexed.event();
            CompilationTimelineEvent.Type type = timelineType(event.getEventType());
            Set<Compilation> consumed = type == CompilationTimelineEvent.Type.QUEUE
                ? consumedQueues
                : consumedNmethods;

            Compilation compilation = compilations.find(
                event.getEventMember(),
                event.getStamp(),
                type,
                consumed
            );

            if (compilation != null) {
                consumed.add(compilation);
            }

            pending.add(new PendingEvent(
                indexed.originalIndex(),
                event,
                type,
                compilation,
                timestampSeconds(type, event, compilation)
            ));
        }

        // Precise timestamps come from the raw lifecycle tags, so order by them
        // while keeping callback order for ties.
        pending.sort(Comparator
            .comparingDouble(PendingEvent::timestampSeconds)
            .thenComparingInt(PendingEvent::originalIndex));

        List<CompilationTimelineEvent> result = new ArrayList<>(pending.size());
        int sequence = 0;

        for (PendingEvent item : pending) {
            result.add(toTimelineEvent(
                sequence++,
                item.type(),
                item.event(),
                item.compilation(),
                item.timestampSeconds(),
                methodIds
            ));
        }

        return List.copyOf(result);
    }

    /**
     * Raw lifecycle-tag stamp in seconds. JITWatch's {@code JITEvent} stamp
     * loses everything below one second (this build truncates to whole seconds
     * before converting to milliseconds), so the matched stage tag is the
     * authoritative source. Falls back to the event stamp only when no stage
     * could be matched.
     */
    private static double timestampSeconds(
        CompilationTimelineEvent.Type type,
        JITEvent event,
        Compilation compilation
    ) {
        Double stamped = TagValues.stampSeconds(ownStageTag(type, compilation));

        return stamped == null ? event.getStamp() / 1_000.0 : stamped;
    }

    private static Tag ownStageTag(CompilationTimelineEvent.Type type, Compilation compilation) {
        if (compilation == null) return null;

        return type == CompilationTimelineEvent.Type.QUEUE
            ? compilation.getTagTaskQueued()
            : compilation.getTagNMethod();
    }

    private static CompilationTimelineEvent toTimelineEvent(
        int sequence,
        CompilationTimelineEvent.Type type,
        JITEvent event,
        Compilation compilation,
        double timestampSeconds,
        MethodIds methodIds
    ) {
        List<Tag> stages = stages(type, compilation);
        CompilationKind kind = compilationKind(stages);

        return CompilationTimelineEvent.builder()
            .sequence(sequence)
            .type(type)
            .timestampSeconds(timestampSeconds)
            .methodId(methodIds.resolve(event.getEventMember()))
            .compileId(compileId(stages, compilation))
            .compiler(compiler(stages))
            .compilationKind(kind)
            .level(level(stages))
            .osrBci(osrBci(kind, stages))
            .build();
    }

    /**
     * Lifecycle tags for the event, most authoritative first. A queue event
     * prefers what was known when it was queued; an nmethod event prefers the
     * emitted nmethod. The task tag is a last-resort fallback for both.
     */
    private static List<Tag> stages(CompilationTimelineEvent.Type type, Compilation compilation) {
        if (compilation == null) {
            return List.of();
        }

        Tag queued = compilation.getTagTaskQueued();
        Tag nmethod = compilation.getTagNMethod();
        Tag task = compilation.getTagTask();

        return type == CompilationTimelineEvent.Type.QUEUE
            ? nonNullTags(queued, nmethod, task)
            : nonNullTags(nmethod, queued, task);
    }

    private static List<Tag> nonNullTags(Tag first, Tag second, Tag third) {
        List<Tag> tags = new ArrayList<>(3);
        if (first != null) tags.add(first);
        if (second != null) tags.add(second);
        if (third != null) tags.add(third);
        return tags;
    }

    private static CompilationTimelineEvent.Type timelineType(EventType eventType) {
        if (eventType == null) return null;

        return switch (eventType) {
            case QUEUE -> CompilationTimelineEvent.Type.QUEUE;
            case NMETHOD_C1, NMETHOD_C2, NMETHOD_J9, NMETHOD_ZING, NMETHOD_FALCON, NMETHOD_JVMCI ->
                CompilationTimelineEvent.Type.NMETHOD;
            // JITWatch's Compilations Timeline deliberately excludes native
            // wrappers. TASK events describe compilation details, not timeline
            // queue/emission points.
            case NMETHOD_C2N, TASK -> null;
        };
    }

    private static String compileId(List<Tag> stages, Compilation compilation) {
        for (Tag tag : stages) {
            String id = TagValues.string(tag, ATTR_COMPILE_ID);
            if (id != null) return id;
        }

        return compilation == null ? null : blankToNull(compilation.getCompileID());
    }

    private static Compiler compiler(List<Tag> stages) {
        for (Tag tag : stages) {
            Compiler compiler = Compiler.classify(TagValues.string(tag, ATTR_COMPILER));
            if (compiler != null) return compiler;
        }

        return null;
    }

    private static CompilationKind compilationKind(List<Tag> stages) {
        for (Tag tag : stages) {
            CompilationKind kind = CompilationKind.from(TagValues.string(tag, ATTR_COMPILE_KIND));
            if (kind != null) return kind;
        }

        return null;
    }

    private static Level level(List<Tag> stages) {
        for (Tag tag : stages) {
            Integer value = TagValues.intValue(tag, ATTR_LEVEL);
            if (value != null) return Level.fromValue(value).orElse(null);
        }

        return null;
    }

    private static Integer osrBci(CompilationKind kind, List<Tag> stages) {
        if (kind != CompilationKind.OSR) return null;

        for (Tag tag : stages) {
            Integer bci = TagValues.intValue(tag, ATTR_OSR_BCI);
            if (bci != null) return bci;
        }

        return null;
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value;
    }

    private static Set<Compilation> identitySet() {
        return Collections.newSetFromMap(new IdentityHashMap<>());
    }

    private record MethodKey(
        String className,
        String memberName,
        String returnType,
        List<String> parameterTypes
    ) {
    }

    private record IndexedEvent(int originalIndex, JITEvent event) {
    }

    private record PendingEvent(
        int originalIndex,
        JITEvent event,
        CompilationTimelineEvent.Type type,
        Compilation compilation,
        double timestampSeconds
    ) {
    }

    /**
     * Resolves a JITWatch member to the id of the matching report method,
     * caching lookups because the same member typically appears in several
     * events. The id is the pre-existing {@code CompiledMethodInfo.methodId}.
     */
    private static final class MethodIds {

        private final Map<MethodKey, UUID> idsBySignature;
        private final Map<IMetaMember, Optional<UUID>> idsByMember = new IdentityHashMap<>();

        private MethodIds(CompiledMethodsInfo methods) {
            Map<MethodKey, UUID> index = new HashMap<>();
            if (methods != null) {
                for (CompiledMethodInfo method : methods.getMethods()) {
                    if (method == null) continue;
                    String[] parameterTypes = method.getParamTypeNames();
                    MethodKey key = new MethodKey(
                        method.getClassSignature(),
                        method.getMemberName(),
                        method.getReturnTypeName(),
                        parameterTypes == null
                            ? List.of()
                            : Arrays.asList(parameterTypes.clone())
                    );
                    index.putIfAbsent(key, method.getMethodId());
                }
            }
            this.idsBySignature = index;
        }

        private UUID resolve(IMetaMember member) {
            if (member == null || idsBySignature.isEmpty()) return null;

            return idsByMember.computeIfAbsent(member, this::lookup).orElse(null);
        }

        private Optional<UUID> lookup(IMetaMember member) {
            try {
                String className = member.getMetaClass() == null
                    ? null
                    : member.getMetaClass().getFullyQualifiedName();
                String[] parameterTypes = member.getParamTypeNames();
                MethodKey key = new MethodKey(
                    className,
                    member.getMemberName(),
                    member.getReturnTypeName(),
                    parameterTypes == null ? List.of() : Arrays.asList(parameterTypes)
                );
                return Optional.ofNullable(idsBySignature.get(key));
            } catch (RuntimeException unresolvedMember) {
                return Optional.empty();
            }
        }
    }

    /**
     * Indexes each member's compilations by lifecycle stamp, so resolving an
     * event is a map lookup instead of a full scan of all compilation records.
     * The index is built lazily per member and excludes C2N wrappers.
     */
    private static final class CompilationIndex {

        private final Map<IMetaMember, Map<Long, List<Compilation>>> queuedByStamp = new IdentityHashMap<>();
        private final Map<IMetaMember, Map<Long, List<Compilation>>> nmethodByStamp = new IdentityHashMap<>();

        private static Map<Long, List<Compilation>> queuedIndex(IMetaMember member) {
            return indexOf(member, true);
        }

        private static Map<Long, List<Compilation>> nmethodIndex(IMetaMember member) {
            return indexOf(member, false);
        }

        private static Map<Long, List<Compilation>> indexOf(IMetaMember member, boolean queued) {
            Map<Long, List<Compilation>> index = new HashMap<>();

            for (Compilation compilation : compilationsOf(member)) {
                if (compilation == null || compilation.isC2N()) continue;

                long stamp = queued
                    ? compilation.getStampTaskQueued()
                    : compilation.getStampNMethodEmitted();
                Tag tag = queued
                    ? compilation.getTagTaskQueued()
                    : compilation.getTagNMethod();

                if (tag != null) {
                    index.computeIfAbsent(stamp, ignored -> new ArrayList<>()).add(compilation);
                }
            }

            return index;
        }

        private static List<Compilation> compilationsOf(IMetaMember member) {
            try {
                List<Compilation> compilations = member.getCompilations();
                return compilations == null ? List.of() : compilations;
            } catch (RuntimeException unresolvedMember) {
                return List.of();
            }
        }

        private Compilation find(
            IMetaMember member,
            long stamp,
            CompilationTimelineEvent.Type type,
            Set<Compilation> consumed
        ) {
            if (member == null) return null;

            Map<Long, List<Compilation>> byStamp = type == CompilationTimelineEvent.Type.QUEUE
                ? queuedByStamp.computeIfAbsent(member, CompilationIndex::queuedIndex)
                : nmethodByStamp.computeIfAbsent(member, CompilationIndex::nmethodIndex);

            List<Compilation> candidates = byStamp.get(stamp);
            if (candidates == null) return null;

            for (Compilation compilation : candidates) {
                if (!consumed.contains(compilation)) {
                    return compilation;
                }
            }

            return null;
        }
    }
}

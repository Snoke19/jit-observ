package com.observe.infrastructure.jitlog.extract.compilation_timeline;

import com.chrisnewland.jitwatch.model.Compilation;
import com.chrisnewland.jitwatch.model.IMetaMember;
import com.chrisnewland.jitwatch.model.Tag;
import com.observe.domain.jitlog.extract.compilation_timeline.CompilationTimelineEvent;
import com.observe.infrastructure.jitlog.extract.TagValues;

import java.util.*;

final class CompilationIndex {

    private final Map<CompilationTimelineEvent.Type, Map<IMetaMember, Map<Long, List<Compilation>>>> byStampByType =
        new EnumMap<>(CompilationTimelineEvent.Type.class);
    private final Map<CompilationTimelineEvent.Type, Map<IMetaMember, Map<Long, Integer>>> eventCounts =
        new EnumMap<>(CompilationTimelineEvent.Type.class);

    CompilationIndex() {
        for (CompilationTimelineEvent.Type type : CompilationTimelineEvent.Type.values()) {
            byStampByType.put(type, new IdentityHashMap<>());
            eventCounts.put(type, new IdentityHashMap<>());
        }
    }

    static Tag ownStageTag(CompilationTimelineEvent.Type type, Compilation compilation) {
        if (compilation == null) return null;

        return type == CompilationTimelineEvent.Type.QUEUE ?
            compilation.getTagTaskQueued() : compilation.getTagNMethod();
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

    private static List<Compilation> compilationsOf(IMetaMember member) {
        try {
            List<Compilation> compilations = member.getCompilations();
            return compilations == null ? List.of() : compilations;
        } catch (RuntimeException unresolvedMember) {
            return List.of();
        }
    }

    void recordEvent(IMetaMember member, long stamp, CompilationTimelineEvent.Type type) {
        if (member != null) {
            eventCounts.get(type).computeIfAbsent(member, ignored -> new HashMap<>()).merge(stamp, 1, Integer::sum);
        }
    }

    Compilation claim(IMetaMember member, long stamp, CompilationTimelineEvent.Type type) {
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

package com.observe.infrastructure.jitlog.extract;

import com.chrisnewland.jitwatch.model.EventType;
import com.observe.domain.jitlog.extract.compilation_timeline.CompilationTimelineEvent;

public final class TimelineEventTypes {

    private TimelineEventTypes() {
    }

    public static CompilationTimelineEvent.Type from(EventType eventType) {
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
}

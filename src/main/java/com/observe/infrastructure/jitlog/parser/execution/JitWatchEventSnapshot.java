package com.observe.infrastructure.jitlog.parser.execution;

import com.chrisnewland.jitwatch.model.JITEvent;

import java.util.*;

public final class JitWatchEventSnapshot {

    private final List<String> parseErrors;
    private final List<String> warnings;
    private final List<String> messages;
    private final List<JITEvent> jitEvents;
    private final Map<JITEvent, Stage> stages;

    public JitWatchEventSnapshot(List<String> parseErrors,
                                 List<String> warnings,
                                 List<String> messages,
                                 List<JITEvent> jitEvents,
                                 Map<JITEvent, Stage> stages) {
        this.parseErrors = immutableCopy(parseErrors);
        this.warnings = immutableCopy(warnings);
        this.messages = immutableCopy(messages);
        this.jitEvents = immutableCopy(jitEvents);
        this.stages = new IdentityHashMap<>(stages);
    }

    private static <T> List<T> immutableCopy(List<T> source) {
        return List.copyOf(source);
    }

    public List<String> parseErrors() {
        return parseErrors;
    }

    public List<String> warnings() {
        return warnings;
    }

    public List<String> messages() {
        return messages;
    }

    public List<JITEvent> jitEvents() {
        return jitEvents;
    }

    public Stage stageFor(JITEvent event) {
        return stages.get(event);
    }

    public record Stage(Double timestampMillis, Map<String, String> attributes) {
        public Stage {
            attributes = attributes == null
                ? Map.of()
                : Collections.unmodifiableMap(new LinkedHashMap<>(attributes));
        }
    }
}

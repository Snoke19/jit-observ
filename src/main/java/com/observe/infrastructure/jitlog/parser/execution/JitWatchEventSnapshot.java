package com.observe.infrastructure.jitlog.parser.execution;

import com.chrisnewland.jitwatch.model.JITEvent;
import com.chrisnewland.jitwatch.model.Tag;

import java.util.*;

public record JitWatchEventSnapshot(List<String> parseErrors,
                                    List<String> warnings,
                                    List<String> messages,
                                    List<JITEvent> jitEvents,
                                    Map<JITEvent, CapturedTag> capturedTags) {

    public JitWatchEventSnapshot(List<String> parseErrors,
                                 List<String> warnings,
                                 List<String> messages,
                                 List<JITEvent> jitEvents,
                                 Map<JITEvent, CapturedTag> capturedTags) {
        this.parseErrors = immutableCopy(parseErrors);
        this.warnings = immutableCopy(warnings);
        this.messages = immutableCopy(messages);
        this.jitEvents = immutableCopy(jitEvents);
        this.capturedTags = Collections.unmodifiableMap(new IdentityHashMap<>(capturedTags));
    }

    private static <T> List<T> immutableCopy(List<T> source) {
        return List.copyOf(source);
    }

    public CapturedTag capturedTagFor(JITEvent event) {
        return capturedTags.get(event);
    }

    public record CapturedTag(Map<String, String> attributes) {

        public CapturedTag {
            attributes = immutableAttributes(attributes);
        }

        public static CapturedTag from(Tag tag) {
            Objects.requireNonNull(tag, "tag");
            return new CapturedTag(tag.getAttributes());
        }

        private static Map<String, String> immutableAttributes(Map<String, String> attributes) {
            if (attributes == null || attributes.isEmpty()) return Map.of();
            return Collections.unmodifiableMap(new LinkedHashMap<>(attributes));
        }
    }
}

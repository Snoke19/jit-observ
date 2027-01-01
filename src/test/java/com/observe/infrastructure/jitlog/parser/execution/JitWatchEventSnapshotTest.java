package com.observe.infrastructure.jitlog.parser.execution;

import com.chrisnewland.jitwatch.model.EventType;
import com.chrisnewland.jitwatch.model.JITEvent;
import com.chrisnewland.jitwatch.model.Tag;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JitWatchEventSnapshotTest {

    @Test
    void copies_mutable_sources_defensively() {
        List<String> parseErrors = new ArrayList<>(List.of("e"));
        List<String> warnings = new ArrayList<>(List.of("w"));
        List<String> messages = new ArrayList<>(List.of("m"));
        JITEvent event = new JITEvent(1_000L, EventType.QUEUE, null);
        List<JITEvent> events = new ArrayList<>(List.of(event));
        Map<JITEvent, JitWatchEventSnapshot.CapturedTag> tags = new HashMap<>();
        tags.put(event, new JitWatchEventSnapshot.CapturedTag(new HashMap<>(Map.of("compile_id", "1"))));

        JitWatchEventSnapshot snapshot = new JitWatchEventSnapshot(parseErrors, warnings, messages, events, tags);

        parseErrors.clear();
        warnings.clear();
        messages.clear();
        events.clear();
        tags.clear();

        assertThat(snapshot.parseErrors()).containsExactly("e");
        assertThat(snapshot.warnings()).containsExactly("w");
        assertThat(snapshot.messages()).containsExactly("m");
        assertThat(snapshot.jitEvents()).containsExactly(event);
        assertThat(snapshot.capturedTagFor(event)).isNotNull();
    }

    @Test
    void exposed_collections_are_unmodifiable() {
        JITEvent event = new JITEvent(1_000L, EventType.QUEUE, null);
        JitWatchEventSnapshot snapshot = new JitWatchEventSnapshot(
            List.of("e"), List.of("w"), List.of("m"), List.of(event),
            Map.of(event, new JitWatchEventSnapshot.CapturedTag(Map.of("compile_id", "1"))));

        assertThatThrownBy(() -> snapshot.parseErrors().add("x")).isInstanceOf(UnsupportedOperationException.class);
        assertThatThrownBy(() -> snapshot.warnings().add("x")).isInstanceOf(UnsupportedOperationException.class);
        assertThatThrownBy(() -> snapshot.messages().add("x")).isInstanceOf(UnsupportedOperationException.class);
        assertThatThrownBy(() -> snapshot.jitEvents().add(event)).isInstanceOf(UnsupportedOperationException.class);
        assertThatThrownBy(() -> snapshot.capturedTags().clear()).isInstanceOf(UnsupportedOperationException.class);
        assertThatThrownBy(() -> snapshot.capturedTagFor(event).attributes().put("k", "v"))
            .isInstanceOf(UnsupportedOperationException.class);
    }

    @Test
    void captured_tag_is_looked_up_by_event_identity_not_by_equals() {
        JITEvent first = new EqualJitEvent(1_000L);
        JITEvent second = new EqualJitEvent(1_000L);
        JitWatchEventSnapshot snapshot = new JitWatchEventSnapshot(
            List.of(), List.of(), List.of(), List.of(first),
            Map.of(first, new JitWatchEventSnapshot.CapturedTag(Map.of("compile_id", "1"))));

        assertThat(first).isEqualTo(second);
        assertThat(snapshot.capturedTagFor(first)).isNotNull();
        assertThat(snapshot.capturedTagFor(second)).isNull();
    }

    @Test
    void captured_tag_from_tag_captures_parsed_attributes() {
        Tag tag = new Tag("task_queued", "compile_id='7'", true);

        JitWatchEventSnapshot.CapturedTag captured = JitWatchEventSnapshot.CapturedTag.from(tag);

        assertThat(captured.attributes()).containsEntry("compile_id", "7");
        assertThatThrownBy(() -> captured.attributes().put("k", "v"))
            .isInstanceOf(UnsupportedOperationException.class);
        assertThatThrownBy(() -> JitWatchEventSnapshot.CapturedTag.from(null))
            .isInstanceOf(NullPointerException.class);
    }

    private static final class EqualJitEvent extends JITEvent {
        private EqualJitEvent(long stamp) {
            super(stamp, EventType.QUEUE, null);
        }

        @Override
        public boolean equals(Object other) {
            return other instanceof EqualJitEvent;
        }

        @Override
        public int hashCode() {
            return 1;
        }
    }
}

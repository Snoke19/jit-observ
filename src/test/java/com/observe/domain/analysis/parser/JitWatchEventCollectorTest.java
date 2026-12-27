package com.observe.domain.analysis.parser;

import com.chrisnewland.jitwatch.model.EventType;
import com.chrisnewland.jitwatch.model.JITEvent;
import com.chrisnewland.jitwatch.model.Tag;
import com.observe.infrastructure.jitlog.parser.execution.JitWatchEventCollector;
import com.observe.infrastructure.jitlog.parser.execution.JitWatchEventSnapshot;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JitWatchEventCollectorTest {

    @Test
    void fresh_collector_has_empty_channels() {
        JitWatchEventCollector collector = new JitWatchEventCollector();
        JitWatchEventSnapshot snapshot = collector.snapshot();

        assertThat(snapshot.parseErrors()).isEmpty();
        assertThat(snapshot.warnings()).isEmpty();
        assertThat(snapshot.messages()).isEmpty();
    }

    @Test
    void handle_error_is_recorded_as_a_parse_error() {
        JitWatchEventCollector collector = new JitWatchEventCollector();

        collector.handleError("title", "body");
        JitWatchEventSnapshot snapshot = collector.snapshot();

        assertThat(snapshot.parseErrors()).containsExactly("title: body");
        assertThat(snapshot.warnings()).isEmpty();
        assertThat(snapshot.messages()).isEmpty();
    }

    @Test
    void error_entries_are_recorded_as_warnings_without_a_prefix() {
        JitWatchEventCollector collector = new JitWatchEventCollector();

        collector.handleErrorEntry("Missing Compiler attribute <nmethod compile_id='7'/>");
        collector.handleErrorEntry("Hidden/dynamic class files could not be located; see parse log for details.");
        JitWatchEventSnapshot snapshot = collector.snapshot();

        assertThat(snapshot.warnings()).containsExactly(
            "Missing Compiler attribute <nmethod compile_id='7'/>",
            "Hidden/dynamic class files could not be located; see parse log for details.");
        assertThat(snapshot.parseErrors()).isEmpty();
        assertThat(snapshot.messages()).isEmpty();
    }

    @Test
    void log_entries_are_recorded_as_informational() {
        JitWatchEventCollector collector = new JitWatchEventCollector();

        collector.handleLogEntry("Adding configured classpath: file:/app/target/classes/");
        JitWatchEventSnapshot snapshot = collector.snapshot();

        assertThat(snapshot.messages()).containsExactly("Adding configured classpath: file:/app/target/classes/");
        assertThat(snapshot.parseErrors()).isEmpty();
        assertThat(snapshot.warnings()).isEmpty();
    }

    @Test
    void jit_events_are_collected_in_callback_order() {
        JitWatchEventCollector collector = new JitWatchEventCollector();
        JITEvent queue = new JITEvent(1_000L, EventType.QUEUE, null);
        JITEvent nmethod = new JITEvent(2_000L, EventType.NMETHOD_C1, null);

        collector.handleJITEvent(queue);
        collector.handleJITEvent(nmethod);

        assertThat(collector.snapshot().jitEvents()).containsExactly(queue, nmethod);
    }

    @Test
    void severity_is_decided_by_the_channel_not_the_message_text() {
        JitWatchEventCollector collector = new JitWatchEventCollector();

        collector.handleLogEntry("Adding parsed classpath: Error occurs here: not an error");
        collector.handleErrorEntry("mentions errors: no parse error");
        JitWatchEventSnapshot snapshot = collector.snapshot();

        assertThat(snapshot.messages()).hasSize(1);
        assertThat(snapshot.warnings()).hasSize(1);
        assertThat(snapshot.parseErrors()).isEmpty();
    }

    @Test
    void snapshot_preserves_stage_lookup_by_event_identity() {
        JitWatchEventCollector collector = new JitWatchEventCollector();
        JITEvent first = new EqualJitEvent(1_000L);
        JITEvent second = new EqualJitEvent(1_000L);
        collector.captureStage(new Tag("task_queued", "stamp='1.000' compile_id='7'", true));
        collector.handleJITEvent(first);

        JitWatchEventSnapshot snapshot = collector.snapshot();

        assertThat(first).isEqualTo(second);
        assertThat(snapshot.stageFor(first)).isNotNull();
        assertThat(snapshot.stageFor(second)).isNull();
    }

    @Test
    void stage_defensively_copies_attributes_in_order_and_makes_them_unmodifiable() {
        Map<String, String> attributes = new LinkedHashMap<>();
        attributes.put("compile_id", "7");
        attributes.put("level", "3");

        JitWatchEventSnapshot.Stage stage = new JitWatchEventSnapshot.Stage(1_000.0, attributes);
        attributes.put("compile_id", "8");
        attributes.put("other", "value");

        assertThat(stage.attributes()).containsExactly(
            Map.entry("compile_id", "7"),
            Map.entry("level", "3")
        );
        assertThatThrownBy(() -> stage.attributes().put("other", "value"))
            .isInstanceOf(UnsupportedOperationException.class);
    }

    @Test
    void stage_normalizes_null_attributes_to_an_immutable_empty_map() {
        JitWatchEventSnapshot.Stage stage = new JitWatchEventSnapshot.Stage(1_000.0, null);

        assertThat(stage.attributes()).isEmpty();
        assertThatThrownBy(() -> stage.attributes().put("compile_id", "7"))
            .isInstanceOf(UnsupportedOperationException.class);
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

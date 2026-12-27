package com.observe.domain.analysis.parser;

import com.chrisnewland.jitwatch.model.EventType;
import com.chrisnewland.jitwatch.model.JITEvent;
import com.chrisnewland.jitwatch.model.Tag;
import com.observe.domain.jitlog.parser.execution.JitWatchEventCollector;
import com.observe.domain.jitlog.parser.execution.JitWatchEventSnapshot;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JitWatchEventCollectorTest {

    @Test
    void fresh_collector_has_empty_channels() {
        JitWatchEventCollector collector = new JitWatchEventCollector();

        assertThat(collector.parseErrors()).isEmpty();
        assertThat(collector.warnings()).isEmpty();
        assertThat(collector.messages()).isEmpty();
    }

    @Test
    void handle_error_is_recorded_as_a_parse_error() {
        JitWatchEventCollector collector = new JitWatchEventCollector();

        collector.handleError("title", "body");

        assertThat(collector.parseErrors()).containsExactly("title: body");
        assertThat(collector.warnings()).isEmpty();
        assertThat(collector.messages()).isEmpty();
    }

    @Test
    void error_entries_are_recorded_as_warnings_without_a_prefix() {
        JitWatchEventCollector collector = new JitWatchEventCollector();

        collector.handleErrorEntry("Missing Compiler attribute <nmethod compile_id='7'/>");
        collector.handleErrorEntry("Hidden/dynamic class files could not be located; see parse log for details.");

        assertThat(collector.warnings()).containsExactly(
            "Missing Compiler attribute <nmethod compile_id='7'/>",
            "Hidden/dynamic class files could not be located; see parse log for details.");
        assertThat(collector.parseErrors()).isEmpty();
        assertThat(collector.messages()).isEmpty();
    }

    @Test
    void log_entries_are_recorded_as_informational() {
        JitWatchEventCollector collector = new JitWatchEventCollector();

        collector.handleLogEntry("Adding configured classpath: file:/app/target/classes/");

        assertThat(collector.messages()).containsExactly("Adding configured classpath: file:/app/target/classes/");
        assertThat(collector.parseErrors()).isEmpty();
        assertThat(collector.warnings()).isEmpty();
    }

    @Test
    void jit_events_are_collected_in_callback_order() {
        JitWatchEventCollector collector = new JitWatchEventCollector();
        JITEvent queue = new JITEvent(1_000L, EventType.QUEUE, null);
        JITEvent nmethod = new JITEvent(2_000L, EventType.NMETHOD_C1, null);

        collector.handleJITEvent(queue);
        collector.handleJITEvent(nmethod);

        assertThat(collector.jitEvents()).containsExactly(queue, nmethod);
    }

    @Test
    void severity_is_decided_by_the_channel_not_the_message_text() {
        JitWatchEventCollector collector = new JitWatchEventCollector();

        collector.handleLogEntry("Adding parsed classpath: Error occurs here: not an error");
        collector.handleErrorEntry("mentions errors: no parse error");

        assertThat(collector.messages()).hasSize(1);
        assertThat(collector.warnings()).hasSize(1);
        assertThat(collector.parseErrors()).isEmpty();
    }

    @Test
    void snapshot_is_immutable_and_does_not_observe_later_collector_mutations() {
        JitWatchEventCollector collector = new JitWatchEventCollector();
        JITEvent first = new JITEvent(1_000L, EventType.QUEUE, null);
        JITEvent second = new JITEvent(2_000L, EventType.NMETHOD_C1, null);
        collector.handleError("title", "body");
        collector.handleErrorEntry("before warning");
        collector.handleLogEntry("before message");
        collector.handleJITEvent(first);
        collector.handleJITEvent(second);

        JitWatchEventSnapshot snapshot = collector.snapshot();

        collector.handleErrorEntry("after warning");
        collector.handleLogEntry("after message");
        collector.handleJITEvent(new JITEvent(3_000L, EventType.QUEUE, null));

        assertThat(snapshot.parseErrors()).containsExactly("title: body");
        assertThat(snapshot.warnings()).containsExactly("before warning");
        assertThat(snapshot.messages()).containsExactly("before message");
        assertThat(snapshot.jitEvents()).containsExactly(first, second);
        assertThatThrownBy(() -> snapshot.parseErrors().add("other"))
            .isInstanceOf(UnsupportedOperationException.class);
        assertThatThrownBy(() -> snapshot.warnings().add("other"))
            .isInstanceOf(UnsupportedOperationException.class);
        assertThatThrownBy(() -> snapshot.messages().add("other"))
            .isInstanceOf(UnsupportedOperationException.class);
        assertThatThrownBy(() -> snapshot.jitEvents().add(null))
            .isInstanceOf(UnsupportedOperationException.class);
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

package com.observe.domain.analysis.parser;

import com.chrisnewland.jitwatch.model.EventType;
import com.chrisnewland.jitwatch.model.JITEvent;
import com.observe.domain.jitlog.parser.ParseCollector;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class ParseCollectorTest {

    @Test
    void fresh_collector_has_empty_channels() {
        ParseCollector collector = new ParseCollector();

        assertThat(collector.parseErrors()).isEmpty();
        assertThat(collector.warnings()).isEmpty();
        assertThat(collector.messages()).isEmpty();
    }

    @Test
    void handle_error_is_recorded_as_a_parse_error() {
        ParseCollector collector = new ParseCollector();

        collector.handleError("title", "body");

        assertThat(collector.parseErrors()).containsExactly("title: body");
        assertThat(collector.warnings()).isEmpty();
        assertThat(collector.messages()).isEmpty();
    }

    @Test
    void error_entries_are_recorded_as_warnings_without_a_prefix() {
        ParseCollector collector = new ParseCollector();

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
        ParseCollector collector = new ParseCollector();

        collector.handleLogEntry("Adding configured classpath: file:/app/target/classes/");

        assertThat(collector.messages()).containsExactly("Adding configured classpath: file:/app/target/classes/");
        assertThat(collector.parseErrors()).isEmpty();
        assertThat(collector.warnings()).isEmpty();
    }

    @Test
    void jit_events_are_collected_in_callback_order() {
        ParseCollector collector = new ParseCollector();
        JITEvent queue = new JITEvent(1_000L, EventType.QUEUE, null);
        JITEvent nmethod = new JITEvent(2_000L, EventType.NMETHOD_C1, null);

        collector.handleJITEvent(queue);
        collector.handleJITEvent(nmethod);

        assertThat(collector.jitEvents()).containsExactly(queue, nmethod);
    }

    @Test
    void severity_is_decided_by_the_channel_not_the_message_text() {
        ParseCollector collector = new ParseCollector();

        collector.handleLogEntry("Adding parsed classpath: Error occurs here: not an error");
        collector.handleErrorEntry("mentions errors: no parse error");

        assertThat(collector.messages()).hasSize(1);
        assertThat(collector.warnings()).hasSize(1);
        assertThat(collector.parseErrors()).isEmpty();
    }
}

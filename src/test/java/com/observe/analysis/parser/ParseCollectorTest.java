package com.observe.analysis.parser;

import com.observe.domain.analysis.parser.ParseCollector;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("ParseCollector routes each listener callback to its severity channel")
class ParseCollectorTest {

    @Test
    @DisplayName("handleError lands in parseErrors as 'title: body'")
    void test_handle_error_is_recorded_as_a_parse_error() {
        ParseCollector collector = new ParseCollector();

        collector.handleError("title", "body");
        collector.handleError("other", null);

        assertThat(collector.parseErrors()).containsExactly("title: body", "other: null");
        assertThat(collector.warnings()).isEmpty();
        assertThat(collector.messages()).isEmpty();
    }

    @Test
    @DisplayName("handleErrorEntry lands in warnings, stored verbatim without a prefix")
    void test_error_entries_are_recorded_as_warnings_without_a_prefix() {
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
    @DisplayName("handleLogEntry lands in messages as informational, stored verbatim")
    void test_log_entries_are_recorded_as_informational() {
        ParseCollector collector = new ParseCollector();

        collector.handleLogEntry("Adding configured classpath: file:/app/target/classes/");

        assertThat(collector.messages()).containsExactly("Adding configured classpath: file:/app/target/classes/");
        assertThat(collector.parseErrors()).isEmpty();
        assertThat(collector.warnings()).isEmpty();
    }

    @Test
    @DisplayName("severity comes from the callback, never from the message text")
    void test_severity_is_decided_by_the_channel_not_the_message_text() {
        ParseCollector collector = new ParseCollector();

        // A message whose text contains error-like words but arrives through the
        // informational channel must not be counted as a problem.
        collector.handleLogEntry("Adding parsed classpath: Error occurs here: not an error");
        collector.handleErrorEntry("mentions errors: no parse error");

        assertThat(collector.messages()).hasSize(1);
        assertThat(collector.warnings()).hasSize(1);
        assertThat(collector.parseErrors()).isEmpty();
    }

    @Test
    @DisplayName("an unused collector reports empty channels")
    void test_fresh_collector_has_empty_channels() {
        ParseCollector collector = new ParseCollector();

        assertThat(collector.parseErrors()).isEmpty();
        assertThat(collector.warnings()).isEmpty();
        assertThat(collector.messages()).isEmpty();
    }
}

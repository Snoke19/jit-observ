package com.observe.infrastructure.jitlog.parser;

import com.chrisnewland.jitwatch.parser.ILogParser;
import com.observe.domain.jitlog.JitLogFormat;
import com.observe.infrastructure.jitlog.extract.props.classpath.ClassLocations;
import com.observe.infrastructure.jitlog.parser.execution.JitWatchEventSnapshot;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;

class ParsedSessionTest {

    private static final JitWatchEventSnapshot EMPTY_SNAPSHOT =
        new JitWatchEventSnapshot(List.of(), List.of(), List.of(), List.of(), Map.of());
    private static final ClassLocations EMPTY_LOCATIONS = new ClassLocations(Set.of(), List.of());

    private static ParsedSession.ParserOutputs outputs() {
        return new ParsedSession.ParserOutputs(
            mock(ILogParser.class), EMPTY_SNAPSHOT, EMPTY_LOCATIONS, Optional.empty());
    }

    @Test
    void keeps_all_supplied_values() {
        ParsedSession session = new ParsedSession("s1", true, "log.xml", JitLogFormat.HOTSPOT, outputs());

        assertThat(session.sessionId()).isEqualTo("s1");
        assertThat(session.parseCompleted()).isTrue();
        assertThat(session.logDisplayName()).isEqualTo("log.xml");
        assertThat(session.format()).isEqualTo(JitLogFormat.HOTSPOT);
    }

    @Test
    void rejects_missing_required_fields() {
        ParsedSession.ParserOutputs outputs = outputs();

        assertThatThrownBy(() -> new ParsedSession(null, true, "log.xml", JitLogFormat.HOTSPOT, outputs))
            .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new ParsedSession("s1", true, null, JitLogFormat.HOTSPOT, outputs))
            .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new ParsedSession("s1", true, "log.xml", null, outputs))
            .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new ParsedSession("s1", true, "log.xml", JitLogFormat.HOTSPOT, null))
            .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new ParsedSession.ParserOutputs(
            null, EMPTY_SNAPSHOT, EMPTY_LOCATIONS, Optional.empty()))
            .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new ParsedSession.ParserOutputs(
            mock(ILogParser.class), null, EMPTY_LOCATIONS, Optional.empty()))
            .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new ParsedSession.ParserOutputs(
            mock(ILogParser.class), EMPTY_SNAPSHOT, null, Optional.empty()))
            .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new ParsedSession.ParserOutputs(
            mock(ILogParser.class), EMPTY_SNAPSHOT, EMPTY_LOCATIONS, null))
            .isInstanceOf(NullPointerException.class);
    }
}

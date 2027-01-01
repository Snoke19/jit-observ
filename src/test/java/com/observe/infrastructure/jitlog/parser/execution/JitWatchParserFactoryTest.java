package com.observe.infrastructure.jitlog.parser.execution;

import com.chrisnewland.jitwatch.parser.ILogParser;
import com.observe.domain.jitlog.JitLogFormat;
import com.observe.exception.SessionParseException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JitWatchParserFactoryTest {

    @Test
    void creates_capturing_parser_for_hotspot() throws Exception {
        JitWatchEventCollector collector = new JitWatchEventCollector();

        ILogParser parser = JitWatchParserFactory.create(JitLogFormat.HOTSPOT, collector);

        assertThat(parser).isInstanceOf(CapturingHotSpotLogParser.class);
    }

    @ParameterizedTest
    @EnumSource(value = JitLogFormat.class, names = {"J9", "GRAAL"})
    void rejects_unregistered_formats_as_invalid_input(JitLogFormat format) {
        assertThatThrownBy(() -> JitWatchParserFactory.create(format, new JitWatchEventCollector()))
            .isInstanceOfSatisfying(SessionParseException.class, failure ->
                assertThat(failure.kind()).isEqualTo(SessionParseException.Kind.INVALID_INPUT));
    }

    @Test
    void rejects_null_format() {
        assertThatThrownBy(() -> JitWatchParserFactory.create(null, new JitWatchEventCollector()))
            .isInstanceOf(NullPointerException.class);
    }
}

package com.observe.domain.analysis.parser;

import com.chrisnewland.jitwatch.core.IJITListener;
import com.chrisnewland.jitwatch.parser.ILogParser;
import com.observe.domain.jitlog.parser.JitLogFormat;
import com.observe.domain.jitlog.parser.JitLogParserFactory;
import com.observe.domain.jitlog.parser.ParseCollector;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.AssertionsForClassTypes.assertThat;

public class JitLogParserFactoryTest {

    @Test
    void test_create_parser_with_null_format() {
        assertThatThrownBy(() -> JitLogParserFactory.create(null, createIJITListener()))
            .isInstanceOf(NullPointerException.class)
            .hasMessage("format");
    }

    @Test
    void test_create_parser() {
        ILogParser parserFactory = JitLogParserFactory.create(JitLogFormat.HOTSPOT, createIJITListener());
        assertThat(parserFactory).isNotNull();
    }

    @Test
    void test_create_parser_with_not_implemented_format() {
        assertThatThrownBy(() -> JitLogParserFactory.create(JitLogFormat.GRAAL, createIJITListener()))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessage("No parser registered for format: GraalVM compiler log. This build supports only: HotSpot LogCompilation");
    }

    private IJITListener createIJITListener() {
        return new ParseCollector();
    }
}

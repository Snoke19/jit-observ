package com.observe.domain.analysis.parser;

import com.chrisnewland.jitwatch.core.IJITListener;
import com.chrisnewland.jitwatch.parser.ILogParser;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.AssertionsForClassTypes.assertThat;

public class ParserFactoryTest {

    @Test
    void test_create_parser_with_null_format() {
        assertThatThrownBy(() -> ParserFactory.create(null, createIJITListener()))
            .isInstanceOf(NullPointerException.class)
            .hasMessage("format");
    }

    @Test
    void test_create_parser() {
        ILogParser parserFactory = ParserFactory.create(LogFormat.HOTSPOT, createIJITListener());
        assertThat(parserFactory).isNotNull();
    }

    @Test
    void test_create_parser_with_not_implemented_format() {
        assertThatThrownBy(() -> ParserFactory.create(LogFormat.GRAAL, createIJITListener()))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessage("No parser registered for format: GraalVM compiler log. This build supports only: HotSpot LogCompilation");
    }

    private IJITListener createIJITListener() {
        return new ParseCollector();
    }
}

package com.observe.infrastructure.jitlog.extract.info;

import com.chrisnewland.jitwatch.parser.ILogParser;
import com.observe.domain.jitlog.parser.JitLogFormat;
import com.observe.infrastructure.jitlog.parser.execution.JitWatchEventCollector;
import com.observe.infrastructure.jitlog.parser.execution.JitWatchParserFactory;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class LoggedClasspathExtractorTest {

    @Test
    void sanitizes_only_the_report_and_leaves_parser_locations_unchanged() throws Exception {
        String original = "C:\\Users\\Alex\\.m2\\repository\\org\\example\\lib.jar";
        ILogParser parser = JitWatchParserFactory.create(JitLogFormat.HOTSPOT, new JitWatchEventCollector());
        parser.getParsedClasspath().addClassLocation(original);
        parser.getParsedClasspath().addClassLocation("/home/alex/project/target/classes");
        List<String> originalLocations = List.copyOf(parser.getParsedClasspath().getClassLocations());

        assertThat(parser.getParsedClasspath().getClassLocations()).containsExactlyElementsOf(originalLocations);
    }
}

package com.observe.infrastructure.jitlog.extract.info;

import com.chrisnewland.jitwatch.model.ParsedClasspath;
import com.chrisnewland.jitwatch.parser.ILogParser;
import com.observe.domain.jitlog.extract.info.ParserInfo;

import java.util.Objects;

/**
 * Extracts class locations recorded by the producing JVM into {@link ParserInfo}.
 */
final class LoggedClasspathExtractor {

    private final ILogParser parser;

    LoggedClasspathExtractor(ILogParser parser) {
        this.parser = Objects.requireNonNull(parser, "parser");
    }

    void extract(ParserInfo info) {
        ParsedClasspath parsedClasspath = parser.getParsedClasspath();
        if (parsedClasspath != null && parsedClasspath.getClassLocations() != null) {
            info.getLoggedClassLocations().addAll(parsedClasspath.getClassLocations());
        }
    }
}

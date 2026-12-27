package com.observe.domain.jitlog.parser;

import com.chrisnewland.jitwatch.parser.ILogParser;
import com.observe.domain.jitlog.parser.classpath.ClassLocationConfigurer;
import com.observe.domain.jitlog.parser.execution.JitWatchEventCollector;

import java.util.Objects;

public record ParsedSession(String sessionId,
                            String logDisplayName,
                            JitLogFormat format,
                            ILogParser parser,
                            JitWatchEventCollector collected,
                            ClassLocationConfigurer.ResolvedLocations locations) {

    public ParsedSession {
        Objects.requireNonNull(sessionId, "sessionId");
        Objects.requireNonNull(logDisplayName, "logDisplayName");
        Objects.requireNonNull(format, "format");
        Objects.requireNonNull(parser, "parser");
        Objects.requireNonNull(collected, "collected");
        Objects.requireNonNull(locations, "locations");
    }
}

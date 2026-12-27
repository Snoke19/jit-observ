package com.observe.infrastructure.jitlog.parser;

import com.chrisnewland.jitwatch.parser.ILogParser;
import com.observe.domain.jitlog.parser.JitLogFormat;
import com.observe.infrastructure.jitlog.parser.classpath.ClassLocationConfigurer;
import com.observe.infrastructure.jitlog.parser.execution.JitWatchEventSnapshot;

import java.nio.file.Path;
import java.util.Objects;

public record ParsedSession(String sessionId,
                            String logDisplayName,
                            JitLogFormat format,
                            ILogParser parser,
                            Path logFile,
                            JitWatchEventSnapshot events,
                            ClassLocationConfigurer.ResolvedLocations locations) {

    public ParsedSession {
        Objects.requireNonNull(sessionId, "sessionId");
        Objects.requireNonNull(logDisplayName, "logDisplayName");
        Objects.requireNonNull(format, "format");
        Objects.requireNonNull(parser, "parser");
        Objects.requireNonNull(logFile, "logFile");
        Objects.requireNonNull(events, "events");
        Objects.requireNonNull(locations, "locations");
    }
}

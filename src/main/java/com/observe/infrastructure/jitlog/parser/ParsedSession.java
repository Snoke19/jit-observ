package com.observe.infrastructure.jitlog.parser;

import com.chrisnewland.jitwatch.parser.ILogParser;
import com.observe.domain.jitlog.JitLogFormat;
import com.observe.infrastructure.jitlog.extract.props.JvmLogHeaderReader;
import com.observe.infrastructure.jitlog.extract.props.classpath.ClassLocations;
import com.observe.infrastructure.jitlog.parser.execution.JitWatchEventSnapshot;

import java.util.Objects;
import java.util.Optional;

public record ParsedSession(String sessionId,
                            boolean parseCompleted,
                            String logDisplayName,
                            JitLogFormat format,
                            ParserOutputs parserOutputs) {

    public ParsedSession {
        Objects.requireNonNull(sessionId, "sessionId");
        Objects.requireNonNull(logDisplayName, "logDisplayName");
        Objects.requireNonNull(format, "format");
        Objects.requireNonNull(parserOutputs, "parserOutputs");
    }

    public record ParserOutputs(ILogParser parser,
                                JitWatchEventSnapshot eventSnapshot,
                                ClassLocations locations,
                                Optional<JvmLogHeaderReader.JvmLogHeader> jvmLogHeader) {

        public ParserOutputs {
            Objects.requireNonNull(parser, "parser");
            Objects.requireNonNull(eventSnapshot, "eventSnapshot");
            Objects.requireNonNull(locations, "locations");
            Objects.requireNonNull(jvmLogHeader, "jvmLogHeader");
        }
    }
}

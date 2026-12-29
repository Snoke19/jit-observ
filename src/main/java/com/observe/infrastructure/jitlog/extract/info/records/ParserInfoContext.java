package com.observe.infrastructure.jitlog.extract.info.records;

import com.chrisnewland.jitwatch.parser.ILogParser;

import java.nio.file.Path;
import java.util.Objects;

public record ParserInfoContext(Path logFile,
                                ILogParser parser,
                                boolean parseCompleted,
                                SessionMetadata session,
                                ClasspathInfo classpath,
                                ParseDiagnostics diagnostics) {

    public ParserInfoContext {
        Objects.requireNonNull(logFile, "logFile");
        Objects.requireNonNull(parser, "parser");
        Objects.requireNonNull(session, "session");
        Objects.requireNonNull(classpath, "classpath");
        Objects.requireNonNull(diagnostics, "diagnostics");
    }
}

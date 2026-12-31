package com.observe.infrastructure.jitlog.extract.info.records;

import com.chrisnewland.jitwatch.parser.ILogParser;
import com.observe.infrastructure.jitlog.extract.props.JvmLogHeaderReader;
import com.observe.infrastructure.jitlog.extract.props.classpath.ClassLocations;

import java.nio.file.Path;
import java.util.Objects;
import java.util.Optional;

public record ParserInfoContext(Path logFile,
                                ILogParser parser,
                                boolean parseCompleted,
                                SessionMetadata session,
                                ClassLocations classpath,
                                ParseDiagnostics diagnostics,
                                Optional<JvmLogHeaderReader.JvmLogHeader> jvmLogHeader) {

    public ParserInfoContext {
        Objects.requireNonNull(logFile, "logFile");
        Objects.requireNonNull(parser, "parser");
        Objects.requireNonNull(session, "session");
        Objects.requireNonNull(classpath, "classpath");
        Objects.requireNonNull(diagnostics, "diagnostics");
        Objects.requireNonNull(jvmLogHeader, "jvmLogHeader");
    }
}

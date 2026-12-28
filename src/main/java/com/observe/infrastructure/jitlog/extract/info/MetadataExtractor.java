package com.observe.infrastructure.jitlog.extract.info;

import com.chrisnewland.jitwatch.model.IReadOnlyJITDataModel;
import com.chrisnewland.jitwatch.parser.ILogParser;
import com.observe.domain.jitlog.analysis.SessionMetadata;
import com.observe.domain.jitlog.extract.info.ParserInfo;

import java.util.Objects;

/**
 * Extracts basic session and parser metadata into {@link ParserInfo}.
 */
final class MetadataExtractor {

    static final String PARSER_NAME = "JITWatch";
    static final String PARSER_VERSION = "1.7.0";

    private final ILogParser logParser;
    private final IReadOnlyJITDataModel model;
    private final SessionMetadata session;

    MetadataExtractor(ILogParser logParser, SessionMetadata session) {
        this.logParser = Objects.requireNonNull(logParser, "parser");
        this.model = Objects.requireNonNull(logParser.getModel(), "parser model");
        this.session = Objects.requireNonNull(session, "session");
    }

    void extract(ParserInfo info) {
        info.setLogFile(session.logDisplayName());
        info.setMainClass(logParser.getVMCommand());
        info.setJdkMajorVersion(model.getJDKMajorVersion());
        info.setBaseTimestamp(model.getBaseTimestamp());
        info.setParseCompleted(model.getEndOfLogTag() != null);
        info.setParserName(PARSER_NAME);
        info.setParserVersion(PARSER_VERSION);
        info.setLogFormat(session.format().displayName());
    }
}

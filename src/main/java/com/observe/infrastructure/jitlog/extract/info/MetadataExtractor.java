package com.observe.infrastructure.jitlog.extract.info;

import com.chrisnewland.jitwatch.model.IReadOnlyJITDataModel;
import com.chrisnewland.jitwatch.parser.ILogParser;
import com.observe.domain.jitlog.extract.info.ParserInfo;
import com.observe.infrastructure.jitlog.extract.info.records.SessionMetadata;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;

@RequiredArgsConstructor
final class MetadataExtractor {

    static final String PARSER_NAME = "JITWatch";
    static final String PARSER_VERSION = "1.7.0";

    @NonNull
    private final ILogParser logParser;

    @NonNull
    private final SessionMetadata session;

    @NonNull
    private final IReadOnlyJITDataModel model;

    private final boolean parseCompleted;

    void extract(ParserInfo info) {
        info.setLogFile(session.logDisplayName());
        info.setMainClass(logParser.getVMCommand());
        info.setBaseTimestamp(model.getBaseTimestamp());
        info.setParseCompleted(parseCompleted);
        info.setParserName(PARSER_NAME);
        info.setParserVersion(PARSER_VERSION);
        info.setLogFormat(session.format().displayName());
    }
}

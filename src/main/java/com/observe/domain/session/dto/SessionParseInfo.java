package com.observe.domain.session.dto;

import com.observe.domain.session.model.Session;
import com.observe.infrastructure.jitlog.extract.info.records.ParserInfo;

public record SessionParseInfo(String sessionId,
                               Session.State state,
                               Session.Status status,
                               String sessionName,
                               ParserInfo parserInfo
) {
}
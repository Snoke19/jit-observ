package com.observe.domain.session.dto;

import com.observe.domain.jitlog.extract.info.ParserInfo;
import com.observe.domain.session.model.Session;

public record SessionParseInfo(String sessionId,
                               Session.State state,
                               Session.Status status,
                               String sessionName,
                               ParserInfo parserInfo
) {
}
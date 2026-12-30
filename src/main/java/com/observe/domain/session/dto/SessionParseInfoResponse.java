package com.observe.domain.session.dto;

import com.observe.domain.jitlog.ParserInfo;
import com.observe.domain.session.model.Session;

public record SessionParseInfoResponse(String sessionId,
                                       Session.State state,
                                       Session.Status status,
                                       String sessionName,
                                       ParserInfo parserInfo
) {
}
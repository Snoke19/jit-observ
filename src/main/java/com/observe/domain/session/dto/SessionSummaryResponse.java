package com.observe.domain.session.dto;

import java.util.List;

public record SessionSummaryResponse(
    List<SessionsResponse> sessions,
    String workspaceName
) {
}

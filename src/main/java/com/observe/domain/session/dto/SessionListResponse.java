package com.observe.domain.session.dto;

import java.util.List;

public record SessionListResponse(
    List<SessionSummaryResponse> sessions,
    String workspaceName
) {
}

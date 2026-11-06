package com.observe.session.dto;

import com.observe.session.model.Session;

public record SessionResponse(
    String id,
    String name,
    String workspaceId,
    String state,
    String status,
    String createdAt,
    Long reportSize,
    boolean done
) {
    public SessionResponse(Session session) {
        this(
            session.getId().toString(),
            session.getName(),
            session.getWorkspaceId(),
            session.getState() == null ? null : session.getState().name(),
            session.getStatus() == null ? null : session.getStatus().name(),
            session.getCreatedAt() == null ? null : session.getCreatedAt().toString(),
            session.getReportFileSize(),
            session.isDone()
        );
    }
}

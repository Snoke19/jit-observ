package com.observe.session.dto;

import com.observe.session.model.Session;

public final class SessionResponse {

    public final String id;
    public final String name;
    public final String workspaceId;
    public final String state;
    public final String status;
    public final String createdAt;
    public final Long reportSize;
    public final boolean done;

    public SessionResponse(Session session) {
        this.id = session.getId().toString();
        this.name = session.getName();
        this.workspaceId = session.getWorkspaceId();
        this.state = session.getState() == null ? null : session.getState().name();
        this.status = session.getStatus() == null ? null : session.getStatus().name();
        this.createdAt = session.getCreatedAt() == null ? null : session.getCreatedAt().toString();
        this.reportSize = session.getReportFileSize();
        this.done = session.isDone();
    }
}

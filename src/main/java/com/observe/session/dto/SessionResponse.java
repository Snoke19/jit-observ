package com.observe.session.dto;

import com.observe.session.model.Session;

public final class SessionResponse {

    public final String id;
    public final String name;
    public final String workspaceId;
    public final String state;
    public final String status;
    public final String createdAt;
    public final String completedAt;
    public final String loadedAt;
    public final String reportPath;
    public final Long reportSize;
    public final boolean done;
    public final String warning;
    public final String error;

    private SessionResponse(Session session, String warning, String error) {
        this.id = session.getId();
        this.name = session.getName();
        this.workspaceId = session.getWorkspaceId();
        this.state = session.getState() == null ? null : session.getState().name();
        this.status = session.getStatus() == null ? null : session.getStatus().name();
        this.createdAt = session.getCreatedAt() == null ? null : session.getCreatedAt().toString();
        this.completedAt = session.getCompletedAt() == null ? null : session.getCompletedAt().toString();
        this.loadedAt = session.getLoadedAt() == null ? null : session.getLoadedAt().toString();
        this.reportPath = session.getReportPath();
        this.reportSize = session.getReportSize();
        this.done = session.isDone();
        this.warning = warning;
        this.error = error;
    }

    public static SessionResponse of(Session session) {
        return new SessionResponse(session, null, null);
    }

    public static SessionResponse of(Session session, String warning, String error) {
        return new SessionResponse(session, warning, error);
    }
}

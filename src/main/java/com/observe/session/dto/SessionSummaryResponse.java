package com.observe.session.dto;

import com.observe.session.model.Session;

public final class SessionSummaryResponse {

    public final String id;
    public final String name;
    public final String loadedAt;
    public final String state;
    public final String status;
    public final String warning;
    public final String error;

    private SessionSummaryResponse(Session session, String warning, String error) {
        this.id = session.getId();
        this.name = session.getName();
        this.loadedAt = session.getLoadedAt() == null ? null : session.getLoadedAt().toString();
        this.state = session.getState() == null ? null : session.getState().name();
        this.status = session.getStatus() == null ? null : session.getStatus().name();
        this.warning = warning;
        this.error = error;
    }

    public static SessionSummaryResponse of(Session session) {
        return new SessionSummaryResponse(session, null, null);
    }

    public static SessionSummaryResponse of(Session session, String warning, String error) {
        return new SessionSummaryResponse(session, warning, error);
    }
}

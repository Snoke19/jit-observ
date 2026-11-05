package com.observe.session.dto;

import com.observe.session.model.Session;

public final class SessionSummaryResponse {

    public final String id;
    public final String name;
    public final String state;
    public final String status;

    private SessionSummaryResponse(Session session) {
        this.id = session.getId().toString();
        this.name = session.getName();
        this.state = session.getState() == null ? null : session.getState().name();
        this.status = session.getStatus() == null ? null : session.getStatus().name();
    }

    public static SessionSummaryResponse of(Session session) {
        return new SessionSummaryResponse(session);
    }
}

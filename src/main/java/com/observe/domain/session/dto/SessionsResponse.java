package com.observe.domain.session.dto;

import com.observe.domain.session.model.SessionWorkspace;

public record SessionsResponse(String id, String name, String state, String status) {

    public SessionsResponse(SessionWorkspace session) {
        this(
            session.session().getId().toString(),
            session.session().getName(),
            session.session().getState() == null ? null : session.session().getState().name(),
            session.session().getStatus() == null ? null : session.session().getStatus().name()
        );
    }
}

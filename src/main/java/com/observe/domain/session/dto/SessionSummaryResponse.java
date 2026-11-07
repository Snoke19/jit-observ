package com.observe.domain.session.dto;

import com.observe.domain.session.model.Session;

public record SessionSummaryResponse(String id, String name, String state, String status) {

    public SessionSummaryResponse(Session session) {
        this(
            session.getId().toString(),
            session.getName(),
            session.getState() == null ? null : session.getState().name(),
            session.getStatus() == null ? null : session.getStatus().name()
        );
    }
}

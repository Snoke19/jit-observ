package com.observe.domain.session.model;

public record SessionWorkspace(
    Session session,
    String workspaceName
) {
}
package com.observe.workspace.model;

import lombok.Builder;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Builder
public record Workspace(UUID id, String name, String description, Instant createdAt, List<SessionInfo> sessions) {

    public record SessionInfo(UUID id) {
    }

    public static Workspace of(UUID id, String name, String description, Instant createdAt) {
        return new Workspace(id, name, description, createdAt, List.of());
    }

    public static Workspace of(UUID id, String name, String description) {
        return new Workspace(id, name, description, null, List.of());
    }
}
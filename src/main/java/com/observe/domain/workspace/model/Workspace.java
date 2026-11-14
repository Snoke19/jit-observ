package com.observe.domain.workspace.model;

import java.time.Instant;
import java.util.UUID;

public record Workspace(UUID id, String name, String description, Instant createdAt) {

    public static Workspace of(String id, String name) {
        return new Workspace(UUID.fromString(id), name, null, null);
    }

    public static Workspace of(UUID id, String name, String description, Instant createdAt) {
        return new Workspace(id, name, description, createdAt);
    }

    public static Workspace of(UUID id, String name, String description) {
        return new Workspace(id, name, description, null);
    }
}
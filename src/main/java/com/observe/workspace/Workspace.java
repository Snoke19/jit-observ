package com.observe.workspace;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Getter
@Builder
@AllArgsConstructor
public final class Workspace {

    private final UUID id;
    private final String name;
    private final String description;
    private final Instant createdAt;
    private final List<SessionInfo> sessions;

    public record SessionInfo(UUID id) {
    }
}
package com.observe.workspace.dto;

import java.time.Instant;
import java.util.UUID;

public record WorkspaceDto(
    UUID id,
    String name,
    String description,
    Instant createdAt,
    int sessionCount
) {
}

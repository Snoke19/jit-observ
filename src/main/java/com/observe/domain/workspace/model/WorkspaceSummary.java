package com.observe.domain.workspace.model;

import java.time.Instant;
import java.util.UUID;

/**
 * A workspace row with its derived session count, as returned by
 * {@code GET /api/workspaces}.
 */
public record WorkspaceSummary(
    UUID id,
    String name,
    String description,
    Instant createdAt,
    int sessionCount
) {
}

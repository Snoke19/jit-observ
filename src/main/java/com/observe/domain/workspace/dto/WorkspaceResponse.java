package com.observe.domain.workspace.dto;

import com.observe.domain.workspace.model.Workspace;
import com.observe.domain.workspace.model.WorkspaceSummary;

import java.time.Instant;
import java.util.UUID;

public record WorkspaceResponse(
    UUID id,
    String name,
    String description,
    Instant createdAt,
    int sessionCount
) {

    public WorkspaceResponse(Workspace workspace, int sessionCount) {
        this(workspace.id(), workspace.name(), workspace.description(), workspace.createdAt(), sessionCount);
    }

    public WorkspaceResponse(WorkspaceSummary summary) {
        this(summary.id(), summary.name(), summary.description(), summary.createdAt(), summary.sessionCount());
    }
}

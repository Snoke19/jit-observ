package com.observe.exception;

import lombok.Getter;

@Getter
public class WorkspaceMissingException extends RuntimeException {

    private final String workspaceId;

    public WorkspaceMissingException(String workspaceId) {
        super("Workspace not found: " + workspaceId);
        this.workspaceId = workspaceId;
    }
}

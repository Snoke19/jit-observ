package com.observe.exception;

public class WorkspaceConflictException extends RuntimeException {

    public WorkspaceConflictException(String message) {
        super(message);
    }

    public WorkspaceConflictException(String message, Throwable cause) {
        super(message, cause);
    }
}

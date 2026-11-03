package com.observe.exception;

import lombok.Getter;

@Getter
public class StorageFailedException extends RuntimeException {

    private final String sessionId;

    public StorageFailedException(String sessionId) {
        super("Storage failed for session: " + sessionId);
        this.sessionId = sessionId;
    }

    public StorageFailedException(String sessionId, Throwable cause) {
        super("Storage failed for session: " + sessionId, cause);
        this.sessionId = sessionId;
    }
}

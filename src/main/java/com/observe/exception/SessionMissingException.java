package com.observe.exception;

import lombok.Getter;

@Getter
public class SessionMissingException extends RuntimeException {

    private final String sessionId;

    public SessionMissingException(String sessionId) {
        super("Session not found: " + sessionId);
        this.sessionId = sessionId;
    }
}

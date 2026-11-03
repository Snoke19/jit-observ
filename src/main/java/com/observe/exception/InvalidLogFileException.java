package com.observe.exception;

import lombok.Getter;

@Getter
public class InvalidLogFileException extends RuntimeException {

    private final String sessionId;
    private final String reason;

    public InvalidLogFileException(String sessionId, String reason) {
        super("Invalid log file for session " + sessionId + ": " + reason);
        this.sessionId = sessionId;
        this.reason = reason;
    }
}

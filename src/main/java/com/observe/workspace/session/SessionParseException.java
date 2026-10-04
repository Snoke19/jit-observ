package com.observe.workspace.session;

public final class SessionParseException extends Exception {

    public SessionParseException(String message) {
        super(message);
    }

    public SessionParseException(String message, Throwable cause) {
        super(message, cause);
    }
}
package com.observe.exception;

public class ReportFileNotFoundException extends RuntimeException {

    public ReportFileNotFoundException(String sessionId) {
        super("Report could not be read! sessionId: " + sessionId);
    }
}

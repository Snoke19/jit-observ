package com.observe.domain.jitlog.parser;

public record ParseConfiguration(JitLogFormat jitLogFormat, String projectDirectory) {
    public ParseConfiguration {
        if (jitLogFormat == null) {
            throw new IllegalArgumentException("logFormat is required");
        }

        if (projectDirectory == null || projectDirectory.isBlank()) {
            throw new IllegalArgumentException("projectDirectory is required");
        }
    }
}
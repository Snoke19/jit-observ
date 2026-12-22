package com.observe.domain.jitlog.parser;

import lombok.Data;

@Data
public final class ParseConfiguration {
    private final JitLogFormat jitLogFormat;
    private final String projectDirectory;
    private final String jdkHome;

    public ParseConfiguration(JitLogFormat jitLogFormat, String projectDirectory, String jdkHome) {
        if (jitLogFormat == null) {
            throw new IllegalArgumentException("logFormat is required");
        }

        if (projectDirectory == null || projectDirectory.isBlank()) {
            throw new IllegalArgumentException("projectDirectory is required");
        }

        if (jdkHome == null || jdkHome.isBlank()) {
            throw new IllegalArgumentException("jdkHome is required");
        }
        this.jitLogFormat = jitLogFormat;
        this.projectDirectory = projectDirectory;
        this.jdkHome = jdkHome;
    }
}
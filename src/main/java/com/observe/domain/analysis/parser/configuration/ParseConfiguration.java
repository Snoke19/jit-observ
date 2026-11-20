package com.observe.domain.analysis.parser.configuration;

import com.observe.domain.analysis.parser.LogFormat;
import io.javalin.http.Context;
import lombok.Data;

@Data
public final class ParseConfiguration {
    private final LogFormat logFormat;
    private final String projectDirectory;
    private final String jdkHome;

    public ParseConfiguration(LogFormat logFormat, String projectDirectory, String jdkHome) {
        if (logFormat == null) {
            throw new IllegalArgumentException("logFormat is required");
        }

        if (projectDirectory == null || projectDirectory.isBlank()) {
            throw new IllegalArgumentException("projectDirectory is required");
        }

        if (jdkHome == null || jdkHome.isBlank()) {
            throw new IllegalArgumentException("jdkHome is required");
        }
        this.logFormat = logFormat;
        this.projectDirectory = projectDirectory;
        this.jdkHome = jdkHome;
    }

    public static ParseConfiguration from(Context ctx) {
        return new ParseConfiguration(
            LogFormat.parse(ctx.formParam("logFormat")),
            ctx.formParam("projectDirectory"),
            ctx.formParam("jdkHome")
        );
    }
}
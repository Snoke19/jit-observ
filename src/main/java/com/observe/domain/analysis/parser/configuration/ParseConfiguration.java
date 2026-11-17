package com.observe.domain.analysis.parser.configuration;

import com.observe.domain.analysis.parser.LogFormat;
import io.javalin.http.Context;

import java.util.Objects;

public record ParseConfiguration(
    LogFormat logFormat,
    String projectDirectory,
    String jdkHome) {

    public ParseConfiguration {
        Objects.requireNonNull(logFormat, "logFormat is required");

        if (projectDirectory == null || projectDirectory.isBlank()) {
            throw new IllegalArgumentException("projectDirectory is required");
        }

        if (jdkHome == null || jdkHome.isBlank()) {
            throw new IllegalArgumentException("jdkHome is required");
        }
    }

    public static ParseConfiguration from(Context ctx) {
        return new ParseConfiguration(
            LogFormat.parse(ctx.formParam("logFormat")),
            ctx.formParam("projectDirectory"),
            ctx.formParam("jdkHome")
        );
    }
}
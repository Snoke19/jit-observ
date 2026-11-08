package com.observe.domain.session;

import com.observe.domain.analysis.parser.LogFormat;
import com.observe.domain.analysis.parser.ParseConfiguration;
import io.javalin.http.Context;

public final class ParseConfigurationRequest {

    private ParseConfigurationRequest() {
    }

    public static ParseConfiguration readAndValidate(Context ctx) {
        return new ParseConfiguration(
            LogFormat.parse(ctx.formParam("logFormat")),
            ctx.formParam("projectDirectory"),
            ParseConfiguration.parseLocationList(ctx.formParams("classLocations")),
            ParseConfiguration.parseLocationList(ctx.formParams("sourceLocations")),
            ctx.formParam("artifactsDirectory"),
            ParseConfiguration.parseIncludeJdkSources(ctx.formParam("includeJdkSources")),
            ctx.formParam("jdkHome"));
    }
}

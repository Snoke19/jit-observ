package com.observe.domain.compiled_methods;

import io.javalin.config.RoutesConfig;
import io.javalin.http.Context;
import lombok.RequiredArgsConstructor;

import static com.observe.shared.RequestValidation.validateId;

@RequiredArgsConstructor
public class CompiledMethodsController {

    private final CompiledMethodService compiledMethodService;

    public void register(RoutesConfig routes) {
        routes.get("/api/workspaces/{workspaceId}/sessions/{sessionId}/methods", this::getMethods);
    }

    private void getMethods(Context ctx) {
        String workspaceId = validateId(ctx.pathParam("workspaceId"));
        String sessionId = validateId(ctx.pathParam("sessionId"));
        String packageFilter = ctx.queryParam("packageFilter");
        String search = ctx.queryParam("search");

        ctx.json(compiledMethodService.findReportMethods(workspaceId, sessionId, packageFilter, search));
    }
}

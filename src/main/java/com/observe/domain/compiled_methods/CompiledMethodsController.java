package com.observe.domain.compiled_methods;

import io.javalin.config.RoutesConfig;
import io.javalin.http.Context;
import lombok.RequiredArgsConstructor;

import java.util.Objects;
import java.util.UUID;

import static com.observe.shared.RequestValidation.validateId;

@RequiredArgsConstructor
public class CompiledMethodsController {

    private final CompiledMethodService compiledMethodService;

    public void register(RoutesConfig routes) {
        routes.get("/api/workspaces/{workspaceId}/sessions/{sessionId}/methods", this::getMethods);
        routes.get("/api/workspaces/{workspaceId}/sessions/{sessionId}/methods/options", this::getMethodOptions);
        routes.get("/api/workspaces/{workspaceId}/sessions/{sessionId}/methods/{methodId}", this::getMethodById);
        routes.get("/api/workspaces/{workspaceId}/sessions/{sessionId}/methods-packages", this::getMethodPackages);
    }

    private void getMethods(Context ctx) {
        String workspaceId = validateId(ctx.pathParam("workspaceId"));
        String sessionId = validateId(ctx.pathParam("sessionId"));
        String packageFilter = ctx.queryParam("packageFilter");
        String search = ctx.queryParam("search");
        String limit = Objects.requireNonNull(ctx.queryParam("limit"), "limit");
        String offset = Objects.requireNonNull(ctx.queryParam("offset"), "offset");

        ctx.json(compiledMethodService.findReportMethods(
            workspaceId,
            sessionId,
            packageFilter,
            search,
            Integer.parseInt(limit), Integer.parseInt(offset))
        );
    }

    private void getMethodOptions(Context ctx) {
        String workspaceId = validateId(ctx.pathParam("workspaceId"));
        String sessionId = validateId(ctx.pathParam("sessionId"));

        ctx.json(compiledMethodService.findMethodOptions(workspaceId, sessionId));
    }

    private void getMethodById(Context ctx) {
        String workspaceId = validateId(ctx.pathParam("workspaceId"));
        String sessionId = validateId(ctx.pathParam("sessionId"));
        String methodId = validateId(ctx.pathParam("methodId"));

        ctx.json(compiledMethodService.getMethodById(workspaceId, sessionId, UUID.fromString(methodId)));
    }

    private void getMethodPackages(Context ctx) {
        String workspaceId = validateId(ctx.pathParam("workspaceId"));
        String sessionId = validateId(ctx.pathParam("sessionId"));

        ctx.json(compiledMethodService.findMethodPackages(workspaceId, sessionId));
    }
}

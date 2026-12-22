package com.observe.domain.codecache;

import io.javalin.config.RoutesConfig;
import io.javalin.http.Context;
import lombok.RequiredArgsConstructor;

import static com.observe.shared.RequestValidation.validateId;

@RequiredArgsConstructor
public class CodeCacheController {

    private final CodeCacheService codeCacheService;

    public void register(RoutesConfig routes) {
        routes.get("/api/workspaces/{workspaceId}/sessions/{sessionId}/code-cache", this::getCodeCacheEvents);
    }

    private void getCodeCacheEvents(Context ctx) {
        String workspaceId = validateId(ctx.pathParam("workspaceId"));
        String sessionId = validateId(ctx.pathParam("sessionId"));

        ctx.json(codeCacheService.findCodeCacheEvents(workspaceId, sessionId));
    }
}
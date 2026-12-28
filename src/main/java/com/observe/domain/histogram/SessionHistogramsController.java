package com.observe.domain.histogram;

import io.javalin.config.RoutesConfig;
import io.javalin.http.Context;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;

import static com.observe.shared.RequestValidation.validateId;

@RequiredArgsConstructor
public class SessionHistogramsController {

    @NonNull
    private final SessionHistogramsService sessionHistogramsService;

    public void register(RoutesConfig routes) {
        routes.get("/api/workspaces/{workspaceId}/sessions/{sessionId}/histogram/compilation-times", this::getCompilationTimeHistogramPoint);
        routes.get("/api/workspaces/{workspaceId}/sessions/{sessionId}/histogram/bytecode-size", this::getBytecodeSizeHistogramPoint);
        routes.get("/api/workspaces/{workspaceId}/sessions/{sessionId}/histogram/nativecode-size", this::getNativeSizeHistogramPoint);
    }

    public void getCompilationTimeHistogramPoint(Context ctx) {
        String workspaceId = validateId(ctx.pathParam("workspaceId"));
        String sessionId = validateId(ctx.pathParam("sessionId"));

        ctx.json(sessionHistogramsService.findCompilationTimesHistogram(workspaceId, sessionId));
    }

    public void getBytecodeSizeHistogramPoint(Context ctx) {
        String workspaceId = validateId(ctx.pathParam("workspaceId"));
        String sessionId = validateId(ctx.pathParam("sessionId"));

        ctx.json(sessionHistogramsService.findBytecodeSizesHistogram(workspaceId, sessionId));
    }

    public void getNativeSizeHistogramPoint(Context ctx) {
        String workspaceId = validateId(ctx.pathParam("workspaceId"));
        String sessionId = validateId(ctx.pathParam("sessionId"));

        ctx.json(sessionHistogramsService.findNativeSizesHistogram(workspaceId, sessionId));
    }
}

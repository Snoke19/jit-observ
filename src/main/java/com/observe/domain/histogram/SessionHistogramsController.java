package com.observe.domain.histogram;

import io.javalin.config.RoutesConfig;
import io.javalin.http.Context;
import lombok.RequiredArgsConstructor;

import static com.observe.shared.RequestValidation.validateId;

@RequiredArgsConstructor
public class SessionHistogramsController {

    private static final int DEFAULT_BIN_COUNT = 30;
    private static final int MIN_BIN_COUNT = 5;
    private static final int MAX_BIN_COUNT = 60;

    private final SessionHistogramsService sessionHistogramsService;

    public void register(RoutesConfig routes) {
        routes.get("/api/workspaces/{workspaceId}/sessions/{sessionId}/histogram/compilation-times", this::getCompilationTimeHistogramPoint);
        routes.get("/api/workspaces/{workspaceId}/sessions/{sessionId}/histogram/bytecode-size", this::getBytecodeSizeHistogramPoint);
        routes.get("/api/workspaces/{workspaceId}/sessions/{sessionId}/histogram/nativecode-size", this::getNativeSizeHistogramPoint);
    }

    public void getCompilationTimeHistogramPoint(Context ctx) {
        String workspaceId = validateId(ctx.pathParam("workspaceId"));
        String sessionId = validateId(ctx.pathParam("sessionId"));
        int binCount = resolveBinCount(ctx);

        ctx.json(sessionHistogramsService.findCompilationTimesHistogram(workspaceId, sessionId, binCount));
    }

    public void getBytecodeSizeHistogramPoint(Context ctx) {
        String workspaceId = validateId(ctx.pathParam("workspaceId"));
        String sessionId = validateId(ctx.pathParam("sessionId"));
        int binCount = resolveBinCount(ctx);

        ctx.json(sessionHistogramsService.findBytecodeSizesHistogram(workspaceId, sessionId, binCount));
    }

    public void getNativeSizeHistogramPoint(Context ctx) {
        String workspaceId = validateId(ctx.pathParam("workspaceId"));
        String sessionId = validateId(ctx.pathParam("sessionId"));
        int binCount = resolveBinCount(ctx);

        ctx.json(sessionHistogramsService.findNativeSizesHistogram(workspaceId, sessionId, binCount));
    }

    private int resolveBinCount(Context ctx) {
        String raw = ctx.queryParam("binCount");
        if (raw == null || raw.isBlank()) {
            return DEFAULT_BIN_COUNT;
        }

        try {
            int requested = Integer.parseInt(raw.trim());
            return Math.max(MIN_BIN_COUNT, Math.min(MAX_BIN_COUNT, requested));
        } catch (NumberFormatException e) {
            return DEFAULT_BIN_COUNT;
        }
    }
}
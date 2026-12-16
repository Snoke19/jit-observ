package com.observe.domain.session;

import com.observe.domain.analysis.parser.LogFormat;
import com.observe.domain.analysis.parser.configuration.ParseConfiguration;
import com.observe.domain.session.dto.SessionResponse;
import io.javalin.config.RoutesConfig;
import io.javalin.http.Context;
import io.javalin.http.UploadedFile;
import lombok.RequiredArgsConstructor;
import org.jetbrains.annotations.NotNull;

import java.util.UUID;

import static com.observe.shared.RequestValidation.*;

@RequiredArgsConstructor
public final class SessionController {

    @NotNull
    private final SessionService sessionService;

    public void register(RoutesConfig routes) {
        routes.post("/api/workspaces/{workspaceId}/sessions", this::createAndUpload);
        routes.get("/api/workspaces/{workspaceId}/sessions", this::getAll);
        routes.get("/api/workspaces/{workspaceId}/sessions/{sessionId}/parser-info", this::getParserInfo);
        routes.get("/api/workspaces/{workspaceId}/sessions/{sessionId}/compilation-timeline", this::getCompilationTimeline);
        routes.get("/api/workspaces/{workspaceId}/sessions/{sessionId}/methods", this::getMethods);
        // Static segment first: `/methods/{methodId}` would otherwise swallow `options` as a method id.
        routes.get("/api/workspaces/{workspaceId}/sessions/{sessionId}/methods/options", this::getMethodOptions);
        routes.get("/api/workspaces/{workspaceId}/sessions/{sessionId}/methods/{methodId}", this::getMethodById);
        routes.get("/api/workspaces/{workspaceId}/sessions/{sessionId}/methods-packages", this::getMethodPackages);
        routes.delete("/api/workspaces/{workspaceId}/sessions/{sessionId}", this::deleteById);
    }

    static ParseConfiguration parseConfiguration(Context ctx) {
        return new ParseConfiguration(
            LogFormat.parse(ctx.formParam("logFormat")),
            ctx.formParam("projectDirectory"),
            ctx.formParam("jdkHome")
        );
    }

    private void createAndUpload(Context ctx) {
        String workspaceId = validateId(ctx.pathParam("workspaceId"));
        UploadedFile uploaded = validatedFile(ctx.uploadedFile("log"));
        String sessionName = validateSessionName(ctx.formParam("name"));
        String filename = validateFilename(uploaded.filename());
        ParseConfiguration configuration = parseConfiguration(ctx);

        SessionResponse result = uploaded.contentAndClose(fileInput ->
            sessionService.createAndUpload(workspaceId, sessionName, fileInput, filename, configuration));

        ctx.status(201).json(result);
    }

    private void getAll(Context ctx) {
        String workspaceId = validateId(ctx.pathParam("workspaceId"));

        ctx.json(sessionService.findSummariesByWorkspaceId(workspaceId));
    }

    private void getParserInfo(Context ctx) {
        String workspaceId = validateId(ctx.pathParam("workspaceId"));
        String sessionId = validateId(ctx.pathParam("sessionId"));

        ctx.json(sessionService.findReportParserInfo(workspaceId, sessionId));
    }

    private void getCompilationTimeline(Context ctx) {
        String workspaceId = validateId(ctx.pathParam("workspaceId"));
        String sessionId = validateId(ctx.pathParam("sessionId"));

        ctx.json(sessionService.findCompilationTimeline(workspaceId, sessionId));
    }

    private void getMethods(Context ctx) {
        String workspaceId = validateId(ctx.pathParam("workspaceId"));
        String sessionId = validateId(ctx.pathParam("sessionId"));
        String packageFilter = ctx.queryParam("packageFilter");
        String search = ctx.queryParam("search");

        ctx.json(sessionService.findReportMethods(workspaceId, sessionId, packageFilter, search));
    }

    private void getMethodOptions(Context ctx) {
        String workspaceId = validateId(ctx.pathParam("workspaceId"));
        String sessionId = validateId(ctx.pathParam("sessionId"));

        ctx.json(sessionService.findMethodOptions(workspaceId, sessionId));
    }

    private void getMethodById(Context ctx) {
        String workspaceId = validateId(ctx.pathParam("workspaceId"));
        String sessionId = validateId(ctx.pathParam("sessionId"));
        String methodId = validateId(ctx.pathParam("methodId"));

        ctx.json(sessionService.getMethodById(workspaceId, sessionId, UUID.fromString(methodId)));
    }

    private void getMethodPackages(Context ctx) {
        String workspaceId = validateId(ctx.pathParam("workspaceId"));
        String sessionId = validateId(ctx.pathParam("sessionId"));

        ctx.json(sessionService.findMethodPackages(workspaceId, sessionId));
    }

    private void deleteById(Context ctx) {
        String workspaceId = validateId(ctx.pathParam("workspaceId"));
        String sessionId = validateId(ctx.pathParam("sessionId"));

        sessionService.delete(sessionId, workspaceId);
        ctx.status(204);
    }
}
package com.observe.domain.session;

import com.observe.domain.analysis.model.ParserInfo;
import com.observe.domain.session.dto.SessionResponse;
import com.observe.shared.RequestValidation;
import io.javalin.config.RoutesConfig;
import io.javalin.http.Context;
import io.javalin.http.UploadedFile;
import lombok.RequiredArgsConstructor;
import org.jetbrains.annotations.NotNull;

@RequiredArgsConstructor
public final class SessionController {

    @NotNull
    private final SessionService sessionService;

    public void register(RoutesConfig routes) {
        routes.post("/api/workspaces/{workspaceId}/sessions", this::createAndUpload);
        routes.get("/api/workspaces/{workspaceId}/sessions", this::getAll);
        routes.get("/api/workspaces/{workspaceId}/sessions/{sessionId}/parser-info", this::getParserInfo);
        routes.delete("/api/workspaces/{workspaceId}/sessions/{sessionId}", this::deleteById);
    }

    private void createAndUpload(Context ctx) {
        String workspaceId = RequestValidation.validateId(ctx.pathParam("workspaceId"));
        UploadedFile uploaded = RequestValidation.validatedFile(ctx.uploadedFile("log"));
        String sessionName = RequestValidation.validateSessionName(ctx.formParam("name"));
        String filename = RequestValidation.validateFilename(uploaded.filename());

        SessionResponse result = uploaded.contentAndClose(in ->
            sessionService.createAndUpload(workspaceId, sessionName, in, filename));

        ctx.status(201).json(result);
    }

    private void getAll(Context ctx) {
        String workspaceId = RequestValidation.validateId(ctx.pathParam("workspaceId"));
        ctx.json(sessionService.findSummariesByWorkspaceId(workspaceId));
    }

    private void getParserInfo(Context ctx) {
        String workspaceId = RequestValidation.validateId(ctx.pathParam("workspaceId"));
        String sessionId = RequestValidation.validateId(ctx.pathParam("sessionId"));

        ParserInfo info = sessionService.findReportParserInfo(workspaceId, sessionId);
        ctx.json(info);
    }

    private void deleteById(Context ctx) {
        String workspaceId = RequestValidation.validateId(ctx.pathParam("workspaceId"));
        String sessionId = RequestValidation.validateId(ctx.pathParam("sessionId"));

        sessionService.delete(sessionId, workspaceId);
        ctx.status(204);
    }
}
package com.observe.session;

import com.observe.analysis.model.ParserInfo;
import com.observe.session.dto.SessionResponse;
import com.observe.session.model.Session;
import com.observe.shared.web.ApiError;
import com.observe.shared.web.ApiErrorCode;
import com.observe.util.FileUtil;
import io.javalin.config.RoutesConfig;
import io.javalin.http.Context;
import io.javalin.http.UploadedFile;

import java.util.Optional;

public final class SessionController {

    private final SessionService sessionService;

    public SessionController(SessionService sessionService) {
        this.sessionService = sessionService;
    }

    public void register(RoutesConfig routes) {
        routes.post("/api/workspaces/{workspaceId}/sessions", this::create);
        routes.post("/api/workspaces/{workspaceId}/sessions/{sessionId}/upload", this::upload);
        routes.get("/api/workspaces/{workspaceId}/sessions", this::getAll);
        routes.get("/api/workspaces/{workspaceId}/sessions/{id}", this::getById);
        routes.get("/api/workspaces/{workspaceId}/sessions/{id}/parser-info", this::getParserInfo);
        routes.delete("/api/workspaces/{workspaceId}/sessions/{id}", this::deleteById);
    }

    private void create(Context ctx) {
        sessionService.create(ctx.pathParam("workspaceId"))
            .ifPresentOrElse(
                session -> ctx.status(201).json(SessionResponse.of(session)),
                () -> ctx.status(404).json(ApiError.of(ApiErrorCode.WORKSPACE_NOT_FOUND, "No such workspace"))
            );
    }

    private void upload(Context ctx) {
        String workspaceId = ctx.pathParam("workspaceId");
        String sessionId = ctx.pathParam("sessionId");

        UploadedFile uploaded = ctx.uploadedFile("log");
        if (uploaded == null) {
            ctx.status(400).json(ApiError.of(ApiErrorCode.INVALID_REQUEST, "Missing 'log' file part"));
            return;
        }

        final String filename;
        try {
            filename = FileUtil.validateFilename(uploaded.filename());
        } catch (IllegalArgumentException e) {
            ctx.status(400).json(ApiError.of(ApiErrorCode.INVALID_REQUEST, e.getMessage()));
            return;
        }

        UploadResult result = uploaded.contentAndClose(in ->
            sessionService.upload(workspaceId, sessionId, in, filename));

        result.match(
            accepted -> ctx.status(200).json(accepted.session()),
            workspace -> ctx.status(404).json(ApiError.of(ApiErrorCode.WORKSPACE_NOT_FOUND,
                "Workspace not found: " + workspace.workspaceId())),
            missing -> ctx.status(404).json(ApiError.of(ApiErrorCode.SESSION_NOT_FOUND,
                "Session not found: " + missing.sessionId())),
            notReady -> rejectNotPending(ctx, notReady.state()),
            failed -> rejectUploadFailed(ctx, failed.reason())
        );
    }

    private void getAll(Context ctx) {
        ctx.json(sessionService.findAllByWorkspaceId(ctx.pathParam("workspaceId")));
    }

    private void getById(Context ctx) {
        sessionService.findByIdAndWorkspaceId(ctx.pathParam("id"), ctx.pathParam("workspaceId"))
            .ifPresentOrElse(
                session -> ctx.json(SessionResponse.of(session)),
                () -> ctx.status(404).json(ApiError.of(ApiErrorCode.SESSION_NOT_FOUND, "No such session"))
            );
    }

    private void getParserInfo(Context ctx) {
        String workspaceId = ctx.pathParam("workspaceId");
        String sessionId = ctx.pathParam("id");

        Optional<Session> session = sessionService.findByIdAndWorkspaceId(sessionId, workspaceId);
        if (session.isEmpty()) {
            ctx.status(404).json(ApiError.of(ApiErrorCode.SESSION_NOT_FOUND, "No such session"));
            return;
        }

        Optional<ParserInfo> info;
        try {
            info = sessionService.findReportParserInfo(session.orElseThrow());
        } catch (Exception e) {
            ctx.status(422).json(ApiError.of(ApiErrorCode.REPORT_READ_FAILED, "Report could not be read"));
            return;
        }

        info.ifPresentOrElse(
            ctx::json,
            () -> ctx.status(404).json(ApiError.of(ApiErrorCode.REPORT_READ_FAILED, "No report for session"))
        );
    }

    private void deleteById(Context ctx) {
        boolean removed = sessionService.deleteByIdAndWorkspaceId(
            ctx.pathParam("id"), ctx.pathParam("workspaceId"));

        if (!removed) {
            ctx.status(404).json(ApiError.of(ApiErrorCode.SESSION_NOT_FOUND, "No such session"));
            return;
        }

        ctx.status(204);
    }

    private static Object rejectNotPending(Context ctx, Session.State state) {
        return ctx.status(409).json(ApiError.of(ApiErrorCode.SESSION_NOT_PENDING, "Session is not pending: " + state));
    }

    private static Object rejectUploadFailed(Context ctx, String reason) {
        return ctx.status(422).json(ApiError.of(ApiErrorCode.INVALID_LOG, "Upload failed: " + reason));
    }
}
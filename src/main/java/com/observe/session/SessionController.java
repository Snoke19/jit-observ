package com.observe.session;

import com.observe.analysis.model.ParserInfo;
import com.observe.session.dto.SessionResponse;
import com.observe.session.model.Session;
import com.observe.shared.web.ApiError;
import com.observe.shared.web.ApiErrorCode;
import io.javalin.config.RoutesConfig;
import io.javalin.http.Context;
import io.javalin.http.UploadedFile;
import lombok.RequiredArgsConstructor;

import java.util.Optional;

@RequiredArgsConstructor
public final class SessionController {

    private static final int MAX_UPLOAD_FILENAME_LENGTH = 255;

    private final SessionService sessionService;

    public void register(RoutesConfig routes) {
        routes.post("/api/workspaces/{workspaceId}/sessions", this::create);
        routes.post("/api/workspaces/{workspaceId}/sessions/{sessionId}/upload", this::upload);
        routes.get("/api/workspaces/{workspaceId}/sessions", this::getAll);
        routes.get("/api/workspaces/{workspaceId}/sessions/{id}/parser-info", this::getParserInfo);
        routes.delete("/api/workspaces/{workspaceId}/sessions/{id}", this::deleteById);
    }

    private void create(Context ctx) {
        sessionService.create(ctx.pathParam("workspaceId"))
            .ifPresentOrElse(
                session -> ctx.status(201).json(new SessionResponse(session)),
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
            filename = validateFilename(uploaded.filename());
        } catch (IllegalArgumentException e) {
            ctx.status(400).json(ApiError.of(ApiErrorCode.INVALID_REQUEST, e.getMessage()));
            return;
        }

        SessionResponse result = uploaded.contentAndClose(in ->
            sessionService.uploadLog(workspaceId, sessionId, in, filename));

        ctx.status(200).json(result);
    }

    private void getAll(Context ctx) {
        ctx.json(sessionService.findSummariesByWorkspaceId(ctx.pathParam("workspaceId")));
    }

    private void getParserInfo(Context ctx) {
        String workspaceId = ctx.pathParam("workspaceId");
        String sessionId = ctx.pathParam("id");

        Optional<Session> session = sessionService.find(sessionId, workspaceId);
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
        boolean removed = sessionService.delete(ctx.pathParam("id"), ctx.pathParam("workspaceId"));

        if (!removed) {
            ctx.status(404).json(ApiError.of(ApiErrorCode.SESSION_NOT_FOUND, "No such session"));
            return;
        }

        ctx.status(204);
    }

    public static String validateFilename(String filename) {
        if (filename == null || filename.isBlank()) {
            return null;
        }

        if (filename.length() > MAX_UPLOAD_FILENAME_LENGTH) {
            throw new IllegalArgumentException("log filename must be at most " + MAX_UPLOAD_FILENAME_LENGTH + " characters");
        }
        if (filename.chars().anyMatch(Character::isISOControl)) {
            throw new IllegalArgumentException("log filename must not contain control characters");
        }

        return filename;
    }
}
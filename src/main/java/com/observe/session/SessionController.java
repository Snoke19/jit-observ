package com.observe.session;

import com.observe.session.dto.SessionResponse;
import com.observe.session.dto.SessionSummaryResponse;
import com.observe.session.model.Session;
import com.observe.shared.web.ApiError;
import com.observe.shared.web.ApiErrorCode;
import io.javalin.config.RoutesConfig;
import io.javalin.http.Context;
import io.javalin.http.UploadedFile;
import lombok.extern.slf4j.Slf4j;

import java.util.List;
import java.util.Optional;

@Slf4j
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
        Optional<Session> session = sessionService.create(ctx.pathParam("workspaceId"));

        if (session.isEmpty()) {
            ctx.status(404).json(error(ApiErrorCode.WORKSPACE_NOT_FOUND, "No such workspace"));
            return;
        }

        ctx.status(201).json(SessionResponse.of(session.get()));
    }

    private void upload(Context ctx) {
        String workspaceId = ctx.pathParam("workspaceId");
        String sessionId = ctx.pathParam("sessionId");

        UploadedFile uploaded = ctx.uploadedFile("log");
        if (uploaded == null) {
            ctx.status(400).json(error(ApiErrorCode.INVALID_REQUEST, "Missing 'log' file part"));
            return;
        }

        final String filename;
        try {
            filename = normalizeUploadFilename(uploaded.filename());
        } catch (IllegalArgumentException e) {
            ctx.status(400).json(error(ApiErrorCode.INVALID_REQUEST, e.getMessage()));
            return;
        }

        UploadResult result = uploaded.contentAndClose(in ->
            sessionService.upload(workspaceId, sessionId, in, filename));

        result.match(
            accepted -> ctx.status(200).json(accepted.session()),
            workspace -> ctx.status(404).json(error(ApiErrorCode.WORKSPACE_NOT_FOUND,
                "Workspace not found: " + workspace.workspaceId())),
            session -> ctx.status(404).json(error(ApiErrorCode.SESSION_NOT_FOUND,
                "Session not found: " + session.sessionId())),
            notPending -> ctx.status(409).json(error(ApiErrorCode.SESSION_NOT_PENDING,
                "Session is not pending: " + notPending.state())),
            failed -> ctx.status(422).json(error(ApiErrorCode.INVALID_LOG,
                "Upload failed: " + failed.reason()))
        );
    }

    private void getAll(Context ctx) {
        List<SessionSummaryResponse> summaries = sessionService.findAllByWorkspaceId(ctx.pathParam("workspaceId"));
        ctx.json(summaries);
    }

    private void getById(Context ctx) {
        Optional<Session> session = sessionService.findByIdAndWorkspaceId(
            ctx.pathParam("id"), ctx.pathParam("workspaceId"));

        if (session.isEmpty()) {
            ctx.status(404).json(error(ApiErrorCode.SESSION_NOT_FOUND, "No such session"));
            return;
        }

        ctx.json(SessionResponse.of(session.get()));
    }

    private void getParserInfo(Context ctx) {
        String workspaceId = ctx.pathParam("workspaceId");
        String sessionId = ctx.pathParam("id");

        if (sessionService.findByIdAndWorkspaceId(sessionId, workspaceId).isEmpty()) {
            ctx.status(404).json(error(ApiErrorCode.SESSION_NOT_FOUND, "No such session"));
            return;
        }

        Optional<com.observe.analysis.model.ParserInfo> info;
        try {
            info = sessionService.findReportParserInfo(sessionId);
        } catch (Exception e) {
            log.error("Failed to load parser info: sessionId={}", sessionId, e);
            ctx.status(422).json(error(ApiErrorCode.REPORT_READ_FAILED, "Report could not be read"));
            return;
        }
        if (info.isEmpty()) {
            ctx.status(404).json(error(ApiErrorCode.REPORT_READ_FAILED, "No report for session"));
            return;
        }
        ctx.json(info.get());
    }

    private void deleteById(Context ctx) {
        boolean removed = sessionService.deleteByIdAndWorkspaceId(
            ctx.pathParam("id"), ctx.pathParam("workspaceId"));

        if (!removed) {
            ctx.status(404).json(error(ApiErrorCode.SESSION_NOT_FOUND, "No such session"));
            return;
        }

        ctx.status(204);
    }

    private static ApiError error(ApiErrorCode code, String message) {
        return ApiError.of(code, message);
    }

    /**
     * Deterministic upload filename rules (P1.2): the filename is only a
     * display-name fallback when the session has no name yet. A missing or
     * blank filename becomes null (never stored); overlong names are rejected
     * so the stored session name is always bounded.
     */
    static final int MAX_UPLOAD_FILENAME_LENGTH = 255;

    static String normalizeUploadFilename(String filename) {
        if (filename == null || filename.isBlank()) {
            return null;
        }
        if (filename.length() > MAX_UPLOAD_FILENAME_LENGTH) {
            throw new IllegalArgumentException(
                "log filename must be at most " + MAX_UPLOAD_FILENAME_LENGTH + " characters");
        }
        return filename;
    }
}
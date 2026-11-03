package com.observe.session;

import com.observe.session.model.Session;
import com.observe.shared.web.ApiError;
import com.observe.shared.web.ApiErrorCode;
import io.javalin.http.Context;

/**
 * Maps upload outcomes to their HTTP responses.
 */
final class UploadResponseUtil {

    private UploadResponseUtil() {
    }

    public static void respondToUpload(Context ctx, UploadResult result) {
        result.match(
            accepted -> ctx.status(200).json(accepted.session()),
            workspace -> ctx.status(404).json(ApiError.of(ApiErrorCode.WORKSPACE_NOT_FOUND,
                "Workspace not found: " + workspace.workspaceId())),
            missing -> ctx.status(404).json(ApiError.of(ApiErrorCode.SESSION_NOT_FOUND,
                "Session not found: " + missing.sessionId())),
            notReady -> rejectNotPending(ctx, notReady.state()),
            invalid -> rejectInvalidLog(ctx, invalid.reason()),
            failed -> ctx.status(500).json(ApiError.of(ApiErrorCode.STORAGE_ERROR, "Storage operation failed"))
        );
    }

    private static Object rejectNotPending(Context ctx, Session.State state) {
        return ctx.status(409).json(ApiError.of(ApiErrorCode.SESSION_NOT_PENDING, "Session is not pending: " + state));
    }

    private static Object rejectInvalidLog(Context ctx, String reason) {
        return ctx.status(422).json(ApiError.of(ApiErrorCode.INVALID_LOG, "Upload failed: " + reason));
    }
}

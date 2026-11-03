package com.observe.session;

import com.observe.session.dto.SessionResponse;
import com.observe.session.model.Session;
import com.observe.shared.web.ApiError;
import com.observe.shared.web.ApiErrorCode;
import io.javalin.http.Context;
import org.junit.jupiter.api.Test;

import static org.mockito.Mockito.*;

class UploadResponseUtilTest {

    @Test
    void acceptedUploadReturnsSession() {
        Context ctx = mock(Context.class);
        when(ctx.status(200)).thenReturn(ctx);
        SessionResponse session = SessionResponse.of(Session.builder().id("session").state(Session.State.DONE).build());

        UploadResponseUtil.respondToUpload(ctx, new UploadResult.Accepted(session));

        verify(ctx).json(session);
    }

    @Test
    void missingWorkspaceIsReportedAs404() {
        Context ctx = mock(Context.class);
        when(ctx.status(404)).thenReturn(ctx);

        UploadResponseUtil.respondToUpload(ctx, new UploadResult.WorkspaceMissing("workspace"));

        verify(ctx).json(ApiError.of(ApiErrorCode.WORKSPACE_NOT_FOUND, "Workspace not found: workspace"));
    }

    @Test
    void sessionNotPendingIsReportedAs409() {
        Context ctx = mock(Context.class);
        when(ctx.status(409)).thenReturn(ctx);

        UploadResponseUtil.respondToUpload(ctx, new UploadResult.NotPending(Session.State.RUNNING));

        verify(ctx).json(ApiError.of(ApiErrorCode.SESSION_NOT_PENDING, "Session is not pending: RUNNING"));
    }

    @Test
    void invalidLogIsReportedAs422() {
        Context ctx = mock(Context.class);
        when(ctx.status(422)).thenReturn(ctx);

        UploadResponseUtil.respondToUpload(ctx, new UploadResult.InvalidLog("session", "invalid log"));

        verify(ctx).json(ApiError.of(ApiErrorCode.INVALID_LOG, "Upload failed: invalid log"));
    }

    @Test
    void storageFailureIsReportedAs500WithoutInternalDetails() {
        Context ctx = mock(Context.class);
        when(ctx.status(500)).thenReturn(ctx);

        UploadResponseUtil.respondToUpload(ctx, new UploadResult.StorageFailed("session"));

        verify(ctx).json(ApiError.of(ApiErrorCode.STORAGE_ERROR, "Storage operation failed"));
    }

    @Test
    void sessionDeletedDuringUploadIsReportedAs404() {
        Context ctx = mock(Context.class);
        when(ctx.status(404)).thenReturn(ctx);

        UploadResponseUtil.respondToUpload(ctx, new UploadResult.SessionMissing("session"));

        verify(ctx).json(ApiError.of(ApiErrorCode.SESSION_NOT_FOUND, "Session not found: session"));
    }
}

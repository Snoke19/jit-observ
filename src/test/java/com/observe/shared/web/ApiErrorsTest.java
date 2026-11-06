package com.observe.shared.web;

import com.observe.exception.*;
import com.observe.session.model.Session;
import com.observe.shared.persistence.jdbc.JdbcException;
import com.observe.shared.transaction.TransactionException;
import io.javalin.http.Context;
import io.javalin.http.HandlerType;
import org.junit.jupiter.api.Test;
import org.sqlite.SQLiteErrorCode;
import org.sqlite.SQLiteException;

import static org.mockito.Mockito.*;

class ApiErrorsTest {

    @Test
    void workspaceMissingIsReportedAs404() {
        Context ctx = mock(Context.class);
        when(ctx.status(404)).thenReturn(ctx);

        ApiErrors.handleWorkspaceMissing(new WorkspaceMissingException("ws-1"), ctx);

        verify(ctx).json(ApiError.of(ApiErrorCode.WORKSPACE_NOT_FOUND, "Workspace not found"));
    }

    @Test
    void sessionMissingIsReportedAs404() {
        Context ctx = mock(Context.class);
        when(ctx.status(404)).thenReturn(ctx);

        ApiErrors.handleSessionMissing(new SessionMissingException("sess-1"), ctx);

        verify(ctx).json(ApiError.of(ApiErrorCode.SESSION_NOT_FOUND, "Session not found"));
    }

    @Test
    void sessionNotPendingIsReportedAs409() {
        Context ctx = mock(Context.class);
        when(ctx.status(409)).thenReturn(ctx);

        ApiErrors.handleNotPending(new NotPendingException(Session.State.RUNNING), ctx);

        verify(ctx).json(ApiError.of(ApiErrorCode.SESSION_NOT_PENDING, "Session is not pending: RUNNING"));
    }

    @Test
    void invalidLogIsReportedAs422() {
        Context ctx = mock(Context.class);
        when(ctx.status(422)).thenReturn(ctx);

        ApiErrors.handleInvalidLog(new InvalidLogFileException("sess-1", "bad log xml"), ctx);

        verify(ctx).json(ApiError.of(ApiErrorCode.INVALID_LOG, "Invalid log file: bad log xml"));
    }

    @Test
    void storageFailedIsReportedAs500() {
        Context ctx = mock(Context.class);
        when(ctx.status(500)).thenReturn(ctx);

        ApiErrors.handleStorageFailed(new StorageFailedException("sess-1"), ctx);

        verify(ctx).json(ApiError.of(ApiErrorCode.STORAGE_ERROR, "Storage operation failed"));
    }

    @Test
    void repositoryUniqueConstraintIsReportedAs409() {
        Context ctx = mock(Context.class);
        when(ctx.status(409)).thenReturn(ctx);

        SQLiteException sqlite = new SQLiteException("SQLITE_CONSTRAINT_UNIQUE: duplicate name", SQLiteErrorCode.SQLITE_CONSTRAINT_UNIQUE);
        JdbcException repoEx = new JdbcException("failed insert", sqlite);

        ApiErrors.handleJdbcException(repoEx, ctx);

        verify(ctx).json(ApiError.of(ApiErrorCode.WORKSPACE_NAME_CONFLICT, "Resource already exists"));
    }

    @Test
    void repositoryGenericFailureIsReportedAs500() {
        Context ctx = mock(Context.class);
        when(ctx.status(500)).thenReturn(ctx);

        JdbcException repoEx = new JdbcException("failed query", new RuntimeException("db down"));

        ApiErrors.handleJdbcException(repoEx, ctx);

        verify(ctx).json(ApiError.of(ApiErrorCode.STORAGE_ERROR, "Storage operation failed"));
    }

    @Test
    void transactionFailureIsReportedAsStorageError() {
        Context ctx = mock(Context.class);
        when(ctx.status(500)).thenReturn(ctx);

        ApiErrors.handleTransactionException(
            new TransactionException("Failed to commit transaction; outcome may be uncertain", new RuntimeException("db")),
            ctx
        );

        verify(ctx).json(ApiError.of(ApiErrorCode.STORAGE_ERROR, "Storage operation failed"));
    }

    @Test
    void illegalArgumentIsReportedAs400() {
        Context ctx = mock(Context.class);
        when(ctx.status(400)).thenReturn(ctx);

        ApiErrors.handleIllegalArgument(new IllegalArgumentException("invalid name parameter"), ctx);

        verify(ctx).json(ApiError.of(ApiErrorCode.INVALID_REQUEST, "invalid name parameter"));
    }

    @Test
    void genericExceptionIsReportedAs500() {
        Context ctx = mock(Context.class);
        when(ctx.status(500)).thenReturn(ctx);
        when(ctx.method()).thenReturn(HandlerType.GET);
        when(ctx.path()).thenReturn("/api/test");

        ApiErrors.handleGenericException(new RuntimeException("unexpected NPE"), ctx);

        verify(ctx).json(ApiError.of(ApiErrorCode.INTERNAL_ERROR, "Internal server error"));
    }

    @Test
    void unpredictedCheckedExceptionIsReportedAs500WithGeneralMessage() {
        Context ctx = mock(Context.class);
        when(ctx.status(500)).thenReturn(ctx);
        when(ctx.method()).thenReturn(HandlerType.POST);
        when(ctx.path()).thenReturn("/api/workspaces/ws-1/sessions/sess-1/upload");

        ApiErrors.handleGenericException(new Exception("unexpected checked failure"), ctx);

        verify(ctx).status(500);
        verify(ctx).json(ApiError.of(ApiErrorCode.INTERNAL_ERROR, "Internal server error"));
    }
}

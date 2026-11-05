package com.observe.shared.web;

import com.observe.exception.*;
import com.observe.shared.persistence.jdbc.JdbcException;
import com.observe.shared.transaction.TransactionException;
import io.javalin.config.RoutesConfig;
import io.javalin.http.Context;
import jakarta.servlet.ServletException;
import lombok.extern.slf4j.Slf4j;
import org.eclipse.jetty.http.HttpException;
import org.sqlite.SQLiteException;

import java.util.concurrent.CompletionException;
import java.util.concurrent.ExecutionException;

import static com.observe.shared.web.ApiErrorCode.*;

@Slf4j
public final class ApiErrors {

    private ApiErrors() {
    }

    public static void register(RoutesConfig routes) {
        routes.exception(WorkspaceMissingException.class, ApiErrors::handleWorkspaceMissing);
        routes.exception(SessionMissingException.class, ApiErrors::handleSessionMissing);
        routes.exception(NotPendingException.class, ApiErrors::handleNotPending);
        routes.exception(InvalidLogFileException.class, ApiErrors::handleInvalidLog);
        routes.exception(StorageFailedException.class, ApiErrors::handleStorageFailed);
        routes.exception(JdbcException.class, ApiErrors::handleJdbcException);
        routes.exception(TransactionException.class, ApiErrors::handleTransactionException);
        routes.exception(IllegalArgumentException.class, ApiErrors::handleIllegalArgument);
        routes.exception(ServletException.class, ApiErrors::handleServletException);
        routes.exception(Exception.class, ApiErrors::handleGenericException);
    }

    static void handleWorkspaceMissing(WorkspaceMissingException e, Context ctx) {
        log.debug("Workspace not found [WORKSPACE_NOT_FOUND]: {}", e.getMessage());
        ctx.status(404).json(ApiError.of(WORKSPACE_NOT_FOUND, "Workspace not found"));
    }

    static void handleSessionMissing(SessionMissingException e, Context ctx) {
        log.debug("Session not found [SESSION_NOT_FOUND]: {}", e.getMessage());
        ctx.status(404).json(ApiError.of(SESSION_NOT_FOUND, "Session not found"));
    }

    static void handleNotPending(NotPendingException e, Context ctx) {
        log.debug("Session not pending [SESSION_NOT_PENDING]: {}", e.getMessage());
        ctx.status(409).json(ApiError.of(SESSION_NOT_PENDING, "Session is not pending: " + e.getState()));
    }

    static void handleInvalidLog(InvalidLogFileException e, Context ctx) {
        log.warn("Invalid log file [INVALID_LOG]: {}", e.getMessage());
        ctx.status(422).json(ApiError.of(INVALID_LOG, "Invalid log file: " + e.getReason()));
    }

    static void handleStorageFailed(StorageFailedException e, Context ctx) {
        log.error("Storage failed [STORAGE_ERROR]: {}", e.getMessage(), e);
        serverError(ctx, STORAGE_ERROR, "Storage operation failed");
    }

    static void handleJdbcException(JdbcException e, Context ctx) {
        if (isUniqueViolation(e)) {
            log.warn("Repository conflict [WORKSPACE_NAME_CONFLICT]: {}", e.getMessage(), e);
            conflict(ctx);
        } else {
            log.error("Repository failure [STORAGE_ERROR]", e);
            serverError(ctx, STORAGE_ERROR, "Storage operation failed");
        }
    }

    static void handleTransactionException(TransactionException e, Context ctx) {
        log.error("Transaction failure [STORAGE_ERROR]: {}", e.getMessage(), e);
        serverError(ctx, STORAGE_ERROR, "Storage operation failed");
    }

    static void handleIllegalArgument(IllegalArgumentException e, Context ctx) {
        log.debug("Bad request [INVALID_REQUEST]: {}", e.getMessage());
        badRequest(ctx, e.getMessage());
    }

    static void handleGenericException(Exception e, Context ctx) {
        log.error("Unpredicted exception occurred [INTERNAL_ERROR]: method={}, path={}, type={}, message={}",
            ctx.method(), ctx.path(), e.getClass().getName(), e.getMessage(), e);
        serverError(ctx, INTERNAL_ERROR, "Internal server error");
    }

    static void handleServletException(ServletException exception, Context ctx) {
        if (!(exception.getCause() instanceof HttpException.RuntimeException badMessage)
            || badMessage.getCode() != 400
            || !"bad multipart".equals(badMessage.getReason())) {
            log.error("Uncaught servlet exception [INTERNAL_ERROR]: method={}, path={}, type={}, message={}",
                ctx.method(), ctx.path(), exception.getClass().getName(), exception.getMessage(), exception);
            serverError(ctx, INTERNAL_ERROR, "Internal server error");
            return;
        }

        Throwable cause = badMessage.getCause();
        while (cause instanceof CompletionException || cause instanceof ExecutionException) {
            cause = cause.getCause();
        }

        if (isMultipartSizeLimit(cause)) {
            log.debug("Multipart size limit exceeded [PAYLOAD_TOO_LARGE]");
            ctx.status(413).json(ApiError.of(PAYLOAD_TOO_LARGE, "Uploaded file exceeds the allowed size"));
            return;
        }

        log.debug("Malformed multipart request [INVALID_REQUEST]: {}", cause == null ? "no cause" : cause.getMessage());
        badRequest(ctx, "Malformed multipart request");
    }

    private static boolean isMultipartSizeLimit(Throwable cause) {
        return cause instanceof IllegalStateException
            && cause.getMessage() != null
            && cause.getMessage().matches(
            "(?:max length exceeded|max file size exceeded|max memory file size exceeded"
                + "|headers max length exceeded): [0-9]+|Form is larger than max length [0-9]+"
        );
    }

    private static void conflict(Context ctx) {
        ctx.status(409).json(ApiError.of(WORKSPACE_NAME_CONFLICT, "Resource already exists"));
    }

    private static void badRequest(Context ctx, String message) {
        ctx.status(400).json(ApiError.of(INVALID_REQUEST, message));
    }

    private static void serverError(Context ctx, ApiErrorCode code, String message) {
        ctx.status(500).json(ApiError.of(code, message));
    }

    static boolean isUniqueViolation(Throwable e) {
        for (Throwable t = e; t != null; t = t.getCause()) {
            if (t instanceof SQLiteException sqlite &&
                sqlite.getResultCode() != null &&
                sqlite.getResultCode().name().contains("CONSTRAINT_UNIQUE")) {
                return true;
            }

            String message = t.getMessage();
            if (message != null && message.contains("SQLITE_CONSTRAINT_UNIQUE")) {
                return true;
            }
        }

        return false;
    }
}

package com.observe.shared.web;

import com.observe.shared.persistence.sqlite.statement.RepositoryException;
import io.javalin.config.RoutesConfig;
import io.javalin.http.Context;
import jakarta.servlet.ServletException;
import lombok.extern.slf4j.Slf4j;
import org.eclipse.jetty.http.HttpException;
import org.sqlite.SQLiteException;

import java.util.concurrent.CompletionException;
import java.util.concurrent.ExecutionException;

@Slf4j
public final class ApiErrors {

    private ApiErrors() {
    }

    /**
     * Log-level policy (P2.3), consistent across the API:
     *
     * <ul>
     *   <li>ERROR with a stacktrace for server faults (5xx, uncaught) —
     *       something is broken and needs attention.</li>
     *   <li>WARN with a stacktrace for handled degradations worth noticing
     *       (constraint conflicts surfacing as 409s).</li>
     *   <li>DEBUG without a stacktrace for routine client-caused failures
     *       (400s, which the frontend's own validation normally prevents).</li>
     * </ul>
     *
     * <p>All error logs carry the request/session MDC set by
     * {@link RequestCorrelation}; messages never carry internal details (P1.1).
     */
    public static void register(RoutesConfig routes) {

        routes.exception(RepositoryException.class, (e, ctx) -> {
            if (isUniqueViolation(e)) {
                log.warn("Repository conflict [WORKSPACE_NAME_CONFLICT]: {}", e.getMessage(), e);
                conflict(ctx);
            } else {
                log.error("Repository failure [STORAGE_ERROR]", e);
                serverError(ctx, ApiErrorCode.STORAGE_ERROR, "Storage operation failed");
            }
        });

        routes.exception(IllegalArgumentException.class, (e, ctx) -> {
            log.debug("Bad request [INVALID_REQUEST]: {}", e.getMessage());
            badRequest(ctx, e.getMessage());
        });

        routes.exception(ServletException.class, ApiErrors::handleServletException);
        routes.exception(Exception.class, (e, ctx) -> {
            log.error("Uncaught exception [INTERNAL_ERROR]", e);
            serverError(ctx, ApiErrorCode.INTERNAL_ERROR, "Internal server error");
        });
    }

    static void handleServletException(ServletException exception, Context ctx) {
        if (!(exception.getCause() instanceof HttpException.RuntimeException badMessage)
            || badMessage.getCode() != 400
            || !"bad multipart".equals(badMessage.getReason())) {
            log.error("Uncaught servlet exception [INTERNAL_ERROR]", exception);
            serverError(ctx, ApiErrorCode.INTERNAL_ERROR, "Internal server error");
            return;
        }

        Throwable cause = badMessage.getCause();
        while (cause instanceof CompletionException || cause instanceof ExecutionException) {
            cause = cause.getCause();
        }

        if (isMultipartSizeLimit(cause)) {
            log.debug("Multipart size limit exceeded [PAYLOAD_TOO_LARGE]");
            ctx.status(413).json(ApiError.of(ApiErrorCode.PAYLOAD_TOO_LARGE, "Uploaded file exceeds the allowed size"));
            return;
        }

        log.debug("Malformed multipart request [INVALID_REQUEST]: {}", cause == null ? "no cause" : cause.getMessage());
        badRequest(ctx, "Malformed multipart request");
    }

    private static boolean isMultipartSizeLimit(Throwable cause) {
        return cause instanceof IllegalStateException && cause.getMessage() != null
            && cause.getMessage().matches("(?:max length exceeded|max file size exceeded|max memory file size exceeded"
            + "|headers max length exceeded): [0-9]+|Form is larger than max length [0-9]+");
    }

    private static void conflict(Context ctx) {
        ctx.status(409).json(ApiError.of(ApiErrorCode.WORKSPACE_NAME_CONFLICT, "Resource already exists"));
    }

    private static void badRequest(Context ctx, String message) {
        ctx.status(400).json(ApiError.of(ApiErrorCode.INVALID_REQUEST, message));
    }

    private static void serverError(Context ctx, ApiErrorCode code, String message) {
        ctx.status(500).json(ApiError.of(code, message));
    }

    static boolean isUniqueViolation(Throwable e) {
        for (Throwable t = e; t != null; t = t.getCause()) {

            if (t instanceof SQLiteException sqlite
                && sqlite.getResultCode() != null
                && sqlite.getResultCode().name().contains("CONSTRAINT_UNIQUE")) {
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

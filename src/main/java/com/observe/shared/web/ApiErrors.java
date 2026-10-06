package com.observe.shared.web;

import com.observe.shared.persistence.sqlite.statement.RepositoryException;
import io.javalin.config.RoutesConfig;
import io.javalin.http.Context;
import lombok.extern.slf4j.Slf4j;
import org.sqlite.SQLiteException;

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

        routes.exception(Exception.class, (e, ctx) -> {
            log.error("Uncaught exception [INTERNAL_ERROR]", e);
            serverError(ctx, ApiErrorCode.INTERNAL_ERROR, "Internal server error");
        });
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
package com.observe.shared.web;

import com.observe.shared.persistence.sqlite.statement.RepositoryException;
import io.javalin.config.RoutesConfig;
import io.javalin.http.Context;
import lombok.extern.slf4j.Slf4j;
import org.sqlite.SQLiteException;

import java.util.LinkedHashMap;
import java.util.Map;

@Slf4j
public final class ApiErrors {

    private ApiErrors() {
    }

    public static void register(RoutesConfig routes) {

        routes.exception(RepositoryException.class, (e, ctx) -> {
            if (isUniqueViolation(e)) {
                log.error("Repository conflict: {}", e.getMessage(), e);
                conflict(ctx, "Resource already exists");
            } else {
                log.error("Repository failure", e);
                serverError(ctx, "Storage operation failed");
            }
        });

        routes.exception(IllegalArgumentException.class, (e, ctx) -> {
            log.error("Bad request: {}", e.getMessage(), e);
            badRequest(ctx, e.getMessage());
        });

        routes.exception(Exception.class, (e, ctx) -> {
            log.error("Uncaught exception", e);
            serverError(ctx, "Internal server error");
        });
    }

    private static void conflict(Context ctx, String message) {
        ctx.status(409).json(error(message));
    }

    private static void badRequest(Context ctx, String message) {
        ctx.status(400).json(error(message));
    }

    private static void serverError(Context ctx, String message) {
        ctx.status(500).json(error(message));
    }

    private static Map<String, Object> error(String message) {
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("error", message == null ? "Unknown error" : message);
        return out;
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
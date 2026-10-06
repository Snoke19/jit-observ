package com.observe.shared.web;

import io.javalin.config.RoutesConfig;
import io.javalin.http.Context;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;

import java.util.Map;
import java.util.UUID;

/**
 * Request correlation for every HTTP request (P2.3).
 *
 * <ul>
 *   <li>{@code requestId}: honored from an inbound {@code X-Request-ID} header
 *       when present (so callers can correlate), otherwise generated. Always
 *       echoed back as a response header.</li>
 *   <li>{@code workspaceId} / {@code sessionId}: copied from the matched route's
 *       path parameters when present (session routes use {@code id} or
 *       {@code sessionId}).</li>
 * </ul>
 *
 * <p>Values live in the SLF4J MDC, so every log statement during the request
 * carries them (see {@code logback.xml} {@code %mdc}). The MDC is cleared
 * after the request because Jetty reuses threads. A structured completion
 * line ({@code request completed}) is logged per request at DEBUG for 2xx/3xx,
 * WARN for 4xx, ERROR for 5xx — consistent with {@link ApiErrors}.
 */
@Slf4j
public final class RequestCorrelation {

    public static final String REQUEST_ID_HEADER = "X-Request-ID";

    static final String REQUEST_ID_KEY = "requestId";
    static final String WORKSPACE_ID_KEY = "workspaceId";
    static final String SESSION_ID_KEY = "sessionId";

    private RequestCorrelation() {
    }

    public static void register(RoutesConfig routes) {
        // `before` runs before routing, so only the request ID is assigned
        // here: it must exist even for unmatched routes (404s). Path params
        // are only populated after the route matches, hence `beforeMatched`.
        // `after` handlers run even when an exception mapper handled the
        // request, so the MDC is always cleared (Jetty reuses threads).
        routes.before(RequestCorrelation::assignRequestId);
        routes.beforeMatched(RequestCorrelation::correlatePathParams);
        routes.after(RequestCorrelation::logCompletion);
    }

    private static void assignRequestId(Context ctx) {
        String requestId = ctx.header(REQUEST_ID_HEADER);
        if (requestId == null || requestId.isBlank()) {
            requestId = UUID.randomUUID().toString();
        }
        MDC.put(REQUEST_ID_KEY, requestId);
        ctx.header(REQUEST_ID_HEADER, requestId);
    }

    private static void correlatePathParams(Context ctx) {
        Map<String, String> pathParams = ctx.pathParamMap();
        if (pathParams.containsKey(WORKSPACE_ID_KEY)) {
            MDC.put(WORKSPACE_ID_KEY, pathParams.get(WORKSPACE_ID_KEY));
        }
        // Session routes nest the session id under a workspace
        // (`{sessionId}` on upload, `{id}` elsewhere); a bare `{id}` on
        // `/api/workspaces/{id}` is the workspace id, never a session.
        String sessionId = firstPresent(pathParams);
        if (sessionId != null && (pathParams.containsKey(SESSION_ID_KEY)
            || pathParams.containsKey(WORKSPACE_ID_KEY))) {
            MDC.put(SESSION_ID_KEY, sessionId);
        }
    }

    private static void logCompletion(Context ctx) {
        try {
            int status = ctx.statusCode();
            if (status >= 500) {
                log.error("request completed: method={} path={} status={}",
                    ctx.method(), ctx.path(), status);
            } else if (status >= 400) {
                log.warn("request completed: method={} path={} status={}",
                    ctx.method(), ctx.path(), status);
            } else {
                log.debug("request completed: method={} path={} status={}",
                    ctx.method(), ctx.path(), status);
            }
        } finally {
            MDC.clear();
        }
    }

    private static String firstPresent(Map<String, String> params) {
        for (String name : new String[]{RequestCorrelation.SESSION_ID_KEY, "id"}) {
            if (params.containsKey(name)) {
                return params.get(name);
            }
        }
        return null;
    }
}

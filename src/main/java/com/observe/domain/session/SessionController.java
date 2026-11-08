package com.observe.domain.session;

import com.observe.domain.analysis.parser.LogFormat;
import com.observe.domain.analysis.parser.ParseConfiguration;
import com.observe.domain.session.dto.SessionResponse;
import io.javalin.config.RoutesConfig;
import io.javalin.http.Context;
import io.javalin.http.UploadedFile;
import lombok.RequiredArgsConstructor;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.List;

import static com.observe.shared.RequestValidation.*;

@RequiredArgsConstructor
public final class SessionController {

    @NotNull
    private final SessionService sessionService;

    public void register(RoutesConfig routes) {
        routes.post("/api/workspaces/{workspaceId}/sessions", this::createAndUpload);
        routes.get("/api/workspaces/{workspaceId}/sessions", this::getAll);
        routes.get("/api/workspaces/{workspaceId}/sessions/{sessionId}/parser-info", this::getParserInfo);
        routes.delete("/api/workspaces/{workspaceId}/sessions/{sessionId}", this::deleteById);
    }

    private void createAndUpload(Context ctx) {
        String workspaceId = validateId(ctx.pathParam("workspaceId"));
        UploadedFile uploaded = validatedFile(ctx.uploadedFile("log"));
        String sessionName = validateSessionName(ctx.formParam("name"));
        String filename = validateFilename(uploaded.filename());
        ParseConfiguration configuration = readConfiguration(ctx);

        SessionResponse result = uploaded.contentAndClose(in ->
            sessionService.createAndUpload(workspaceId, sessionName, in, filename, configuration));

        ctx.status(201).json(result);
    }

    /**
     * Reads the per-request parsing configuration from the multipart body
     * fields. Every field is optional; omitting one means "use the default /
     * fallback behavior". An invalid value (e.g. a non-boolean
     * {@code includeJdkSources}) answers 400 INVALID_REQUEST like every other
     * malformed input.
     */
    private static ParseConfiguration readConfiguration(Context ctx) {
        return new ParseConfiguration(
            logFormat(ctx.formParam("logFormat")),
            ctx.formParam("projectDirectory"),
            locationList(ctx.formParams("classLocations")),
            locationList(ctx.formParams("sourceLocations")),
            ctx.formParam("artifactsDirectory"),
            includeJdkSources(ctx.formParam("includeJdkSources")),
            ctx.formParam("jdkHome"));
    }

    public static LogFormat logFormat(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }

        LogFormat format = LogFormat.fromKey(value);
        if (format == null) {
            throw new IllegalArgumentException("Invalid 'logFormat' form field: '" + value
                + "'. Known formats: " + LogFormat.keys());
        }
        return format;
    }

    /**
     * Location list fields accept repeated {@code classLocations} fields or a
     * single comma-separated value, matching the documented form of the former
     * properties-based configuration. Entries are trimmed; blanks are dropped.
     *
     * @return null when no field was sent, meaning "no locations"
     */
    public static List<String> locationList(List<String> values) {
        if (values == null || values.isEmpty()) {
            return null;
        }

        List<String> locations = new ArrayList<>();
        for (String value : values) {
            if (value == null) continue;
            for (String part : value.split(",")) {
                String trimmed = part.trim();
                if (!trimmed.isEmpty()) {
                    locations.add(trimmed);
                }
            }
        }
        return locations.isEmpty() ? null : locations;
    }

    /**
     * Omission stays distinguishable from an explicit {@code false}: no field
     * (or blank) means null, which the configuration record maps to its
     * "default true" behavior.
     */
    public static Boolean includeJdkSources(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        if (value.equalsIgnoreCase("true")) {
            return true;
        }
        if (value.equalsIgnoreCase("false")) {
            return false;
        }
        throw new IllegalArgumentException("Invalid 'includeJdkSources' form field: expected 'true' or 'false'");
    }

    private void getAll(Context ctx) {
        String workspaceId = validateId(ctx.pathParam("workspaceId"));

        ctx.json(sessionService.findSummariesByWorkspaceId(workspaceId));
    }

    private void getParserInfo(Context ctx) {
        String workspaceId = validateId(ctx.pathParam("workspaceId"));
        String sessionId = validateId(ctx.pathParam("sessionId"));

        ctx.json(sessionService.findReportParserInfo(workspaceId, sessionId));
    }

    private void deleteById(Context ctx) {
        String workspaceId = validateId(ctx.pathParam("workspaceId"));
        String sessionId = validateId(ctx.pathParam("sessionId"));

        sessionService.delete(sessionId, workspaceId);
        ctx.status(204);
    }
}
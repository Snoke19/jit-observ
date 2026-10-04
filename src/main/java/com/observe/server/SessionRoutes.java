package com.observe.server;

import com.observe.server.dto.SessionSummary;
import com.observe.workspace.FileSlot;
import com.observe.workspace.Workspace;
import com.observe.workspace.session.ParseExecutor;
import com.observe.workspace.session.Session;
import com.observe.workspace.session.SessionIds;
import com.observe.workspace.session.SessionStore;
import io.javalin.config.RoutesConfig;
import io.javalin.http.Context;
import io.javalin.http.UploadedFile;
import lombok.extern.slf4j.Slf4j;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

@Slf4j
public final class SessionRoutes {

    private final SessionStore store;
    private final Workspace workspace;
    private final ParseExecutor executor;

    public SessionRoutes(SessionStore store,
                         Workspace workspace,
                         ParseExecutor executor) {
        this.store = store;
        this.workspace = workspace;
        this.executor = executor;
    }

    /**
     * Registers every session route on the Javalin config's routes object.
     *
     * <p>Javalin 7 requires routes to be defined during application creation,
     * inside the {@code Javalin.create(config -> ...)} block — they can no longer
     * be attached to the {@code Javalin} instance after {@code .start()}.
     *
     * @param routes {@code config.routes} from the Javalin config block
     */
    public void register(RoutesConfig routes) {
        routes.get("/api/health", this::health);
        routes.post("/api/sessions", this::create);
        routes.get("/api/sessions/{id}", this::getById);
        routes.get("/api/sessions", this::getAll);
        routes.delete("/api/sessions/{id}", this::deleteById);
    }

    private void health(Context ctx) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("status", "ok");
        body.put("sessions", store.size());
        body.put("parseQueue", executor.queued());

        ctx.json(body);
    }

    private void create(Context ctx) throws IOException {
        UploadedFile uploaded = ctx.uploadedFile("log");
        if (uploaded == null) {
            ctx.status(400).json(error("Missing 'log' file part"));
            return;
        }

        String staging = "staging-" + UUID.randomUUID();
        try (InputStream in = uploaded.content()) {
            workspace.save(staging, FileSlot.PRIMARY_LOG, in);
        }

        Path staged = workspace.find(staging, FileSlot.PRIMARY_LOG)
            .orElseThrow(() -> new IOException("Staged file missing immediately after write: " + staging));
        String id = SessionIds.of(staged, uploaded.filename());

        Session existing = store.get(id);
        if (existing != null && existing.getState() != Session.State.FAILED) {
            workspace.deleteSession(staging);
            ctx.status(200).json(SessionSummary.of(existing));
            return;
        }

        Path logPath = workspace.promoteStagedDir(staging, id).resolve(FileSlot.PRIMARY_LOG.filename());
        Session pending = store.put(Session.pending(id, uploaded.filename(), logPath));

        if (!executor.submit(pending)) {
            store.update(id, s -> s.failed("parse queue is full"));
            ctx.status(503).json(error("Too many parses in flight; retry shortly"));
            return;
        }

        log.info("Session {} accepted for parsing", id);

        ctx.status(202).json(SessionSummary.of(pending));
    }

    private void getAll(Context ctx) {
        List<SessionSummary> summaries = store.all().stream()
            .map(SessionSummary::of)
            .collect(Collectors.toList());

        ctx.json(summaries);
    }

    private void getById(Context ctx) {
        Session session = store.get(ctx.pathParam("id"));

        if (session == null) {
            ctx.status(404).json(error("No such session"));
            return;
        }

        ctx.json(session);
    }

    private void deleteById(Context ctx) {
        String id = ctx.pathParam("id");
        boolean removed = store.remove(id);

        if (!removed) {
            ctx.status(404).json(error("No such session"));
            return;
        }

        workspace.deleteSession(id);

        ctx.status(204);
    }

    private static Map<String, Object> error(String message) {
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("error", message == null ? "unknown error" : message);
        return out;
    }
}
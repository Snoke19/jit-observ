package com.observe.domain.workspace;

import com.observe.domain.workspace.dto.WorkspaceRequest;
import com.observe.domain.workspace.dto.WorkspaceResponse;
import com.observe.domain.workspace.validation.WorkspaceValidation;
import com.observe.shared.RequestValidation;
import io.javalin.config.RoutesConfig;
import io.javalin.http.Context;
import lombok.RequiredArgsConstructor;

@RequiredArgsConstructor
public final class WorkspaceController {

    private final WorkspaceService workspaceService;

    public void register(RoutesConfig routes) {
        routes.post("/api/workspaces", this::create);
        routes.get("/api/workspaces", this::getAll);
        routes.put("/api/workspaces/{id}", this::update);
        routes.delete("/api/workspaces/{id}", this::deleteById);
    }

    static WorkspaceRequest parseRequest(Context ctx) {
        WorkspaceRequest body;

        try {
            body = ctx.bodyAsClass(WorkspaceRequest.class);
        } catch (Exception e) {
            throw new IllegalArgumentException("Invalid JSON body: expecting {\"name\": \"...\", \"description\": \"...\"}", e);
        }

        if (body == null) {
            throw new IllegalArgumentException("Invalid JSON body: expecting an object, got null");
        }

        String name = WorkspaceValidation.requireName(body.name());
        WorkspaceValidation.checkDescription(body.description());

        return new WorkspaceRequest(name, body.description());
    }

    private void getAll(Context ctx) {
        ctx.json(workspaceService.findAll());
    }

    private void create(Context ctx) {
        WorkspaceRequest body = parseRequest(ctx);
        WorkspaceResponse created = workspaceService.create(body.name(), body.description());

        ctx.status(201).json(created);
    }

    private void deleteById(Context ctx) {
        String id = RequestValidation.validateId(ctx.pathParam("id"));

        workspaceService.deleteById(id);
        ctx.status(204);
    }

    private void update(Context ctx) {
        String id = RequestValidation.validateId(ctx.pathParam("id"));
        WorkspaceRequest body = parseRequest(ctx);

        ctx.json(workspaceService.update(id, body.name(), body.description()));
    }
}

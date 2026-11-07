package com.observe.domain.workspace;

import com.observe.domain.workspace.dto.WorkspaceDto;
import com.observe.domain.workspace.dto.WorkspaceRequest;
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

    private void create(Context ctx) {
        WorkspaceRequest body = WorkspaceRequest.readAndValidate(ctx);
        WorkspaceDto created = workspaceService.create(body.name(), body.description());

        ctx.status(201).json(created);
    }

    private void getAll(Context ctx) {
        ctx.json(workspaceService.findAll());
    }

    private void update(Context ctx) {
        String id = RequestValidation.validateId(ctx.pathParam("id"));
        WorkspaceRequest body = WorkspaceRequest.readAndValidate(ctx);

        ctx.json(workspaceService.update(id, body.name(), body.description()));
    }

    private void deleteById(Context ctx) {
        String id = RequestValidation.validateId(ctx.pathParam("id"));

        workspaceService.deleteById(id);
        ctx.status(204);
    }
}

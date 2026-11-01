package com.observe.workspace;

import com.observe.shared.web.ApiError;
import com.observe.shared.web.ApiErrorCode;
import com.observe.workspace.dto.WorkspaceDto;
import com.observe.workspace.dto.WorkspaceRequest;
import com.observe.workspace.model.Workspace;
import com.observe.workspace.validation.WorkspaceValidation;
import io.javalin.config.RoutesConfig;
import io.javalin.http.Context;
import lombok.extern.slf4j.Slf4j;

import java.util.List;
import java.util.Optional;

@Slf4j
public final class WorkspaceController {

    private final WorkspaceService workspaceService;

    public WorkspaceController(WorkspaceService workspaceService) {
        this.workspaceService = workspaceService;
    }

    public void register(RoutesConfig routes) {
        routes.post("/api/workspaces", this::create);
        routes.get("/api/workspaces", this::getAll);
        routes.get("/api/workspaces/{id}", this::getById);
        routes.put("/api/workspaces/{id}", this::update);
        routes.delete("/api/workspaces/{id}", this::deleteById);
    }

    private void create(Context ctx) {
        WorkspaceRequest body = readBody(ctx);
        if (body == null) {
            return;
        }
        String name;
        try {
            name = WorkspaceValidation.requireName(body.name());
            WorkspaceValidation.checkDescription(body.description());
        } catch (IllegalArgumentException e) {
            log.debug("workspace not created: invalid name/description: {}", e.getMessage());
            ctx.status(400).json(error(ApiErrorCode.INVALID_REQUEST, e.getMessage()));
            return;
        }

        Optional<Workspace> created = workspaceService.create(name, body.description());
        if (created.isEmpty()) {
            log.error("workspace not created [STORAGE_ERROR]");
            ctx.status(500).json(error(ApiErrorCode.STORAGE_ERROR, "Failed to create workspace"));
            return;
        }

        log.info("workspace created: workspaceId={}", created.get().id());
        ctx.status(201).json(created.get());
    }

    private void getById(Context ctx) {
        Optional<Workspace> workspace = workspaceService.findById(ctx.pathParam("id"));

        if (workspace.isEmpty()) {
            log.debug("workspace not found");
            ctx.status(404).json(error(ApiErrorCode.WORKSPACE_NOT_FOUND, "No such workspace"));
            return;
        }

        ctx.json(workspace.get());
    }

    private void getAll(Context ctx) {
        List<WorkspaceDto> workspace = workspaceService.findAll();

        ctx.json(workspace);
    }

    private void update(Context ctx) {
        WorkspaceRequest body = readBody(ctx);
        if (body == null) {
            return;
        }
        String name;
        try {
            name = WorkspaceValidation.requireName(body.name());
            WorkspaceValidation.checkDescription(body.description());
        } catch (IllegalArgumentException e) {
            log.debug("workspace not updated: invalid name/description: {}", e.getMessage());
            ctx.status(400).json(error(ApiErrorCode.INVALID_REQUEST, e.getMessage()));
            return;
        }

        Optional<Workspace> updated = workspaceService.update(ctx.pathParam("id"), name, body.description());

        if (updated.isEmpty()) {
            log.debug("workspace not updated: not found");
            ctx.status(404).json(error(ApiErrorCode.WORKSPACE_NOT_FOUND, "No such workspace"));
            return;
        }

        log.info("workspace updated");
        ctx.json(updated.get());
    }

    private void deleteById(Context ctx) {
        boolean removed = workspaceService.deleteById(ctx.pathParam("id"));

        if (!removed) {
            log.debug("workspace not deleted: not found");
            ctx.status(404).json(error(ApiErrorCode.WORKSPACE_NOT_FOUND, "No such workspace"));
            return;
        }

        log.info("workspace deleted");
        ctx.status(204);
    }

    private static WorkspaceRequest readBody(Context ctx) {
        try {
            return ctx.bodyAsClass(WorkspaceRequest.class);
        } catch (Exception e) {
            log.debug("Invalid workspace request body", e);
            ctx.status(400).json(error(ApiErrorCode.INVALID_REQUEST,
                "Invalid JSON body: expecting {\"name\": \"...\", \"description\": \"...\"}"));
            return null;
        }
    }

    private static ApiError error(ApiErrorCode code, String message) {
        return ApiError.of(code, message);
    }
}

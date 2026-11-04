package com.observe.workspace;

import com.observe.shared.web.ApiError;
import com.observe.shared.web.ApiErrorCode;
import com.observe.workspace.dto.WorkspaceDto;
import com.observe.workspace.dto.WorkspaceRequest;
import com.observe.workspace.model.Workspace;
import com.observe.workspace.validation.WorkspaceValidation;
import io.javalin.config.RoutesConfig;
import io.javalin.http.Context;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import java.util.List;
import java.util.Optional;

@Slf4j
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
        Optional<ValidatedBody> body = readAndValidate(ctx);
        if (body.isEmpty()) return;

        Optional<Workspace> created = workspaceService.create(body.get().name(), body.get().description());
        if (created.isEmpty()) {
            log.error("Workspace create failed [STORAGE_ERROR]");
            ctx.status(500).json(ApiError.of(ApiErrorCode.STORAGE_ERROR, "Failed to create workspace"));
            return;
        }

        log.info("Workspace created: id={}", created.get().id());
        ctx.status(201).json(created.get());
    }

    private void getAll(Context ctx) {
        List<WorkspaceDto> workspaces = workspaceService.findAll();
        ctx.json(workspaces);
    }

    private void update(Context ctx) {
        String id = ctx.pathParam("id");

        Optional<ValidatedBody> body = readAndValidate(ctx);
        if (body.isEmpty()) return;

        Optional<Workspace> updated = workspaceService.update(id, body.get().name(), body.get().description());
        if (updated.isEmpty()) {
            log.debug("Workspace not found for update: id={}", id);
            ctx.status(404).json(ApiError.of(ApiErrorCode.WORKSPACE_NOT_FOUND, "No such workspace"));
            return;
        }

        log.info("Workspace updated: id={}", id);
        ctx.json(updated.get());
    }

    private void deleteById(Context ctx) {
        String id = ctx.pathParam("id");

        if (!workspaceService.deleteById(id)) {
            log.debug("Workspace not found for delete: id={}", id);
            ctx.status(404).json(ApiError.of(ApiErrorCode.WORKSPACE_NOT_FOUND, "No such workspace"));
            return;
        }

        log.info("Workspace deleted: id={}", id);
        ctx.status(204);
    }

    private Optional<ValidatedBody> readAndValidate(Context ctx) {
        WorkspaceRequest body;

        try {
            body = ctx.bodyAsClass(WorkspaceRequest.class);
        } catch (Exception e) {
            log.debug("Invalid workspace request body", e);

            ctx.status(400).json(ApiError.of(ApiErrorCode.INVALID_REQUEST,
                "Invalid JSON body: expecting {\"name\": \"...\", \"description\": \"...\"}"));
            return Optional.empty();
        }

        if (body == null) {
            ctx.status(400).json(ApiError.of(ApiErrorCode.INVALID_REQUEST, "Invalid JSON body: expecting an object, got null"));
            return Optional.empty();
        }

        try {
            String name = WorkspaceValidation.requireName(body.name());
            WorkspaceValidation.checkDescription(body.description());
            return Optional.of(new ValidatedBody(name, body.description()));
        } catch (IllegalArgumentException e) {
            log.debug("Invalid workspace fields: {}", e.getMessage());

            ctx.status(400).json(ApiError.of(ApiErrorCode.INVALID_REQUEST, e.getMessage()));
            return Optional.empty();
        }
    }

    private record ValidatedBody(String name, String description) {
    }
}

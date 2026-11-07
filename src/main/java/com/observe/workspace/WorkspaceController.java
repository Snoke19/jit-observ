package com.observe.workspace;

import com.observe.shared.RequestValidation;
import com.observe.shared.web.ApiError;
import com.observe.workspace.dto.WorkspaceDto;
import com.observe.workspace.dto.WorkspaceRequest;
import com.observe.workspace.validation.WorkspaceValidation;
import io.javalin.config.RoutesConfig;
import io.javalin.http.Context;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import java.util.Optional;

import static com.observe.shared.web.ApiErrorCode.INVALID_REQUEST;
import static com.observe.shared.web.ApiErrorCode.WORKSPACE_NOT_FOUND;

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

        WorkspaceDto created = workspaceService.create(body.get().name(), body.get().description());
        ctx.status(201).json(created);
    }

    private void getAll(Context ctx) {
        ctx.json(workspaceService.findAll());
    }

    private void update(Context ctx) {
        String id = RequestValidation.validateId(ctx.pathParam("id"));

        Optional<ValidatedBody> body = readAndValidate(ctx);
        if (body.isEmpty()) return;

        Optional<WorkspaceDto> updated = workspaceService.update(id, body.get().name(), body.get().description());
        if (updated.isEmpty()) {
            ctx.status(404).json(ApiError.of(WORKSPACE_NOT_FOUND, "No such workspace"));
            return;
        }

        ctx.json(updated.get());
    }

    private void deleteById(Context ctx) {
        String id = RequestValidation.validateId(ctx.pathParam("id"));

        workspaceService.deleteById(id);
        ctx.status(204);
    }

    private Optional<ValidatedBody> readAndValidate(Context ctx) {
        WorkspaceRequest body;

        try {
            body = ctx.bodyAsClass(WorkspaceRequest.class);
        } catch (Exception e) {
            ctx.status(400).json(ApiError.of(INVALID_REQUEST, "Invalid JSON body: expecting {\"name\": \"...\", \"description\": \"...\"}"));
            return Optional.empty();
        }

        if (body == null) {
            ctx.status(400).json(ApiError.of(INVALID_REQUEST, "Invalid JSON body: expecting an object, got null"));
            return Optional.empty();
        }

        try {
            String name = WorkspaceValidation.requireName(body.name());
            WorkspaceValidation.checkDescription(body.description());
            return Optional.of(new ValidatedBody(name, body.description()));
        } catch (IllegalArgumentException e) {
            log.debug("Invalid workspace fields: {}", e.getMessage());

            ctx.status(400).json(ApiError.of(INVALID_REQUEST, e.getMessage()));
            return Optional.empty();
        }
    }

    private record ValidatedBody(String name, String description) {
    }
}

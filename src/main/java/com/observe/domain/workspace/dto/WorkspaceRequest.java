package com.observe.domain.workspace.dto;

import com.observe.domain.workspace.validation.WorkspaceValidation;
import io.javalin.http.Context;

public record WorkspaceRequest(String name, String description) {

    public static WorkspaceRequest readAndValidate(Context ctx) {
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
}

package com.observe.workspace.repository;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;

@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class WorkspaceSQL {

    public static final String GET_BY_ID = """
        SELECT
            w.id,
            w.name,
            w.description,
            w.created_at,
            s.id AS session_id
        FROM workspaces w
        LEFT JOIN sessions s ON s.workspace_id = w.id
        WHERE w.id = ?
        ORDER BY s.created_at DESC, s.id
        """;

    public static final String EXISTS_BY_ID = """
        SELECT 1 FROM workspaces WHERE id = ?
        """;

    public static final String SAVE = """
        INSERT INTO workspaces (
            id,
            name,
            description,
            created_at
        )
        VALUES (?, ?, ?, ?)
        """;

    public static final String UPDATE = """
        UPDATE workspaces
        SET name = ?, description = ?
        WHERE id = ?
        """;

    public static final String DELETE_BY_ID = """
        DELETE FROM workspaces
        WHERE id = ?
        """;

    public static final String GET_ALL = """
        SELECT
            w.id,
            w.name,
            w.description,
            w.created_at,
            s.id AS session_id
        FROM workspaces w
        LEFT JOIN sessions s ON s.workspace_id = w.id
        ORDER BY w.created_at, w.id, s.created_at DESC, s.id
        """;
}
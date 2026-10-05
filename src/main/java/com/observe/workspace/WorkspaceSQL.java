package com.observe.workspace;

public final class WorkspaceSQL {

    private WorkspaceSQL() {
    }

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
        ORDER BY s.created_at DESC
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
}
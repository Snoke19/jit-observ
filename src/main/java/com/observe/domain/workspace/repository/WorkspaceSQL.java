package com.observe.domain.workspace.repository;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;

@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class WorkspaceSQL {

    public static final String GET_BY_ID = """
        SELECT id, name, description, created_at
        FROM workspaces
        WHERE id = ?
        """;

    public static final String GET_SESSION_IDS_BY_WORKSPACE_ID = """
        SELECT id FROM sessions
        WHERE workspace_id = ?
        """;

    public static final String GET_SESSION_COUNT_BY_WORKSPACE_ID = """
        SELECT COUNT(*) FROM sessions
        WHERE workspace_id = ?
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
            (SELECT COUNT(*) FROM sessions s WHERE s.workspace_id = w.id) AS session_count
        FROM workspaces w
        """;
}
package com.observe.session;

final class SessionSQL {

    private SessionSQL() {
    }

    static final String INSERT = """
        INSERT INTO sessions (
            id,
            name,
            workspace_id,
            state,
            status,
            created_at,
            completed_at,
            loaded_at,
            report_path,
            report_size
        )
        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
        """;

    static final String UPDATE = """
        UPDATE sessions
        SET name = ?,
            state = ?,
            status = ?,
            completed_at = ?,
            report_path = ?,
            report_size = ?
        WHERE id = ?
        """;

    static final String GET_BY_ID = """
        SELECT id, name, workspace_id, state, status, created_at, completed_at, loaded_at, report_path, report_size
        FROM sessions WHERE id = ?
        """;

    static final String GET_BY_ID_AND_WORKSPACE = """
        SELECT id, name, workspace_id, state, status, created_at, completed_at, loaded_at, report_path, report_size
        FROM sessions WHERE id = ? AND workspace_id = ?
        """;

    static final String GET_BY_WORKSPACE = """
        SELECT id, name, workspace_id, state, status, created_at, completed_at, loaded_at, report_path, report_size
        FROM sessions
        WHERE workspace_id = ?
        ORDER BY created_at
        """;

    static final String GET_ALL = """
        SELECT id, name, workspace_id, state, status, created_at, completed_at, loaded_at, report_path, report_size
        FROM sessions
        ORDER BY created_at
        """;

    static final String DELETE_BY_ID = """
        DELETE FROM sessions
        WHERE id = ?
        """;

    static final String DELETE_BY_ID_AND_WORKSPACE = """
        DELETE FROM sessions
        WHERE id = ? AND workspace_id = ?
        """;
}

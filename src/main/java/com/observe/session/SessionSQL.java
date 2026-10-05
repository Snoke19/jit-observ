package com.observe.session;

final class SessionSQL {

    private SessionSQL() {
    }

    static final String INSERT = """
        INSERT INTO sessions (
            id,
            workspace_id,
            state,
            status,
            created_at
        )
        VALUES (?, ?, ?, ?, ?)
        """;

    static final String UPDATE = """
        UPDATE sessions
        SET state = ?,
            status = ?,
            completed_at = ?,
            report_path = ?,
            report_size = ?
        WHERE id = ?
        """;

    static final String GET_BY_ID = """
        SELECT id, workspace_id, state, status, created_at, completed_at, report_path, report_size
        FROM sessions WHERE id = ?
        """;

    static final String GET_BY_WORKSPACE = """
        SELECT id, workspace_id, state, status, created_at, completed_at, report_path, report_size
        FROM sessions
        WHERE workspace_id = ?
        ORDER BY created_at
        """;

    static final String DELETE_BY_ID = """
        DELETE FROM sessions
        WHERE id = ?
        """;
}

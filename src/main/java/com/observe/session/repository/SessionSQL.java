package com.observe.session.repository;

final class SessionSQL {

    private static final String COLUMNS = "id, name, workspace_id, state, status, created_at, report_size";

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
            report_size
        )
        VALUES (?, ?, ?, ?, ?, ?, ?)
        """;

    static final String UPDATE = """
        UPDATE sessions
        SET name = ?,
            state = ?,
            status = ?,
            report_size = ?
        WHERE id = ?
        """;

    static final String CLAIM_FOR_PROCESSING = """
        UPDATE sessions
        SET state = 'RUNNING',
            status = NULL
        WHERE id = ? AND workspace_id = ? AND state IN ('PENDING', 'FAILED')
        """;

    static final String GET_BY_ID_AND_WORKSPACE = "SELECT " + COLUMNS + " FROM sessions WHERE id = ? AND workspace_id = ?";
    static final String GET_BY_WORKSPACE = "SELECT " + COLUMNS + " FROM sessions WHERE workspace_id = ? ORDER BY created_at";
    static final String GET_ALL = "SELECT " + COLUMNS + " FROM sessions ORDER BY created_at";

    static final String DELETE_BY_ID_AND_WORKSPACE = """
        DELETE FROM sessions
        WHERE id = ? AND workspace_id = ?
        """;
}

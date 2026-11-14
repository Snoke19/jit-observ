package com.observe.domain.session.repository;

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

    static final String GET_BY_WORKSPACE = """
        SELECT s.id         as session_id,
               w.id         as workspace_id,
               s.name       as session_name,
               w.name       as workspace_name,
               state        as state,
               status       as status,
               s.created_at as session_created_at,
               w.created_at as workspace_created_at,
               report_size
        FROM sessions as s join workspaces w on w.id = s.workspace_id
        WHERE workspace_id = ?
        ORDER BY session_created_at;
        """;

    static final String GET_BY_ID_AND_WORKSPACE = "SELECT " + COLUMNS + " FROM sessions WHERE id = ? AND workspace_id = ?";
    static final String GET_ALL = "SELECT " + COLUMNS + " FROM sessions ORDER BY created_at";

    static final String DELETE_BY_ID_AND_WORKSPACE = """
        DELETE FROM sessions
        WHERE id = ? AND workspace_id = ?
        """;
}

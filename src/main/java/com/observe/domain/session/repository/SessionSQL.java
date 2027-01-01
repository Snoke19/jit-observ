package com.observe.domain.session.repository;

final class SessionSQL {

    public static final String INSERT = """
        INSERT INTO sessions (
            id,
            name,
            workspace_id,
            state,
            status,
            created_at,
            report_size,
            class_locations
        )
        VALUES (?, ?, ?, ?, ?, ?, ?, ?)
        """;
    public static final String UPDATE = """
        UPDATE sessions
        SET name = ?,
            state = ?,
            status = ?,
            report_size = ?,
            class_locations = ?
        WHERE id = ?
        """;
    private static final String COLUMNS = "id, name, workspace_id, state, status, created_at, report_size, class_locations";

    private SessionSQL() {
    }

    public static final String GET_BY_WORKSPACE = "SELECT " + COLUMNS + " FROM sessions WHERE workspace_id = ? ORDER BY created_at";

    public static final String GET_BY_ID_AND_WORKSPACE = "SELECT " + COLUMNS + " FROM sessions WHERE id = ? AND workspace_id = ?";
    public static final String GET_ALL = "SELECT " + COLUMNS + " FROM sessions ORDER BY created_at";

    public static final String DELETE_BY_ID_AND_WORKSPACE = """
        DELETE FROM sessions
        WHERE id = ? AND workspace_id = ?
        """;
}

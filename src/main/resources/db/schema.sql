CREATE TABLE IF NOT EXISTS workspaces
(
    id          TEXT PRIMARY KEY,
    name        TEXT NOT NULL,
    description TEXT,
    created_at  TEXT NOT NULL
);

CREATE TABLE IF NOT EXISTS sessions
(
    id                TEXT PRIMARY KEY,
    workspace_id      TEXT NOT NULL,
    state             TEXT NOT NULL,
    status            TEXT,
    created_at        TEXT NOT NULL,
    completed_at      TEXT,
    report_path       TEXT,
    report_size       INTEGER,
    persistence_state TEXT NOT NULL DEFAULT 'NONE',

    FOREIGN KEY (workspace_id)
        REFERENCES workspaces (id)
        ON DELETE CASCADE
);

CREATE INDEX IF NOT EXISTS idx_workspaces_created_at
    ON workspaces (created_at);

CREATE INDEX IF NOT EXISTS idx_sessions_workspace_id
    ON sessions (workspace_id);

CREATE INDEX IF NOT EXISTS idx_sessions_created_at
    ON sessions (created_at);
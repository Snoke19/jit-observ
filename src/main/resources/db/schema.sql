CREATE TABLE IF NOT EXISTS workspaces
(
    id         TEXT PRIMARY KEY NOT NULL,
    name       TEXT             NOT NULL,
    description TEXT,
    created_at TEXT             NOT NULL
);

CREATE TABLE IF NOT EXISTS sessions
(
    id              TEXT PRIMARY KEY NOT NULL,
    name            TEXT,
    workspace_id    TEXT             NOT NULL,
    state           TEXT             NOT NULL,
    status          TEXT,
    created_at      INTEGER          NOT NULL,
    report_path     TEXT,
    report_size     INTEGER,
    class_locations TEXT             NOT NULL DEFAULT '[]',

    FOREIGN KEY (workspace_id)
        REFERENCES workspaces (id)
        ON DELETE CASCADE
);

CREATE TABLE IF NOT EXISTS compiled_methods
(
    method_id        TEXT    NOT NULL,
    session_id       TEXT    NOT NULL,

    class_signature  TEXT,
    member_name      TEXT,
    return_type_name TEXT,
    param_type_names TEXT,

    modifiers        TEXT,
    constructor      INTEGER NOT NULL DEFAULT 0,

    created_at       INTEGER NOT NULL,

    compilations              TEXT    NOT NULL DEFAULT '[]',
    last_compile_id           TEXT,
    last_compiler             TEXT,
    last_level                TEXT,
    last_iicount              INTEGER,
    total_compiles            INTEGER NOT NULL DEFAULT 0,
    last_native_size          INTEGER,
    last_queued_millis        REAL,
    last_compile_start_millis REAL,
    last_nmethod_emit_millis  REAL,

    PRIMARY KEY (session_id, method_id),

    FOREIGN KEY (session_id)
        REFERENCES sessions (id)
        ON DELETE CASCADE
);

CREATE INDEX IF NOT EXISTS idx_compiled_methods_session_id
    ON compiled_methods (session_id);

CREATE INDEX IF NOT EXISTS idx_compiled_methods_class_signature
    ON compiled_methods (session_id, class_signature);

CREATE INDEX IF NOT EXISTS idx_compiled_methods_member_name
    ON compiled_methods (session_id, member_name);

CREATE INDEX IF NOT EXISTS idx_workspaces_created_at
    ON workspaces (created_at);

CREATE INDEX IF NOT EXISTS idx_sessions_workspace_id
    ON sessions (workspace_id);

CREATE INDEX IF NOT EXISTS idx_sessions_created_at
    ON sessions (created_at);

CREATE INDEX IF NOT EXISTS idx_sessions_state
    ON sessions (state);
package com.observe.system;

import com.observe.shared.persistence.sqlite.statement.JdbcTemplate;
import com.observe.workspace.file_store.WorkspaceFileStore;
import lombok.extern.slf4j.Slf4j;

import java.nio.file.Files;
import java.util.Objects;

/**
 * Liveness/readiness probe over the two persistence dependencies.
 */
@Slf4j
public final class HealthService {

    private final JdbcTemplate jdbc;
    private final WorkspaceFileStore store;

    public HealthService(JdbcTemplate jdbc, WorkspaceFileStore store) {
        this.jdbc = Objects.requireNonNull(jdbc, "jdbc");
        this.store = Objects.requireNonNull(store, "store");
    }

    public HealthResponse check() {
        boolean database = checkDatabase();
        boolean storage = checkStorage();
        String status = database && storage ? "UP" : "DOWN";
        return new HealthResponse(status, database ? "UP" : "DOWN", storage ? "UP" : "DOWN");
    }

    private boolean checkDatabase() {
        try {
            // Schema presence, not just connectivity: SQLite recreates a deleted database file on connect.
            jdbc.query("SELECT 1 FROM workspaces LIMIT 1", ps -> {
            }, rs -> null);
            return true;
        } catch (RuntimeException e) {
            log.warn("Health check: database unreachable", e);
            return false;
        }
    }

    private boolean checkStorage() {
        return Files.isDirectory(store.root()) && Files.isWritable(store.root());
    }
}

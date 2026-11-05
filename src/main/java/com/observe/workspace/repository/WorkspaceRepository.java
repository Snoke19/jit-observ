package com.observe.workspace.repository;

import com.observe.shared.persistence.jdbc.JdbcTemplate;
import com.observe.shared.persistence.jdbc.StatementBinder;
import com.observe.workspace.model.Workspace;
import lombok.extern.slf4j.Slf4j;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.util.*;

import static com.observe.workspace.repository.WorkspaceSQL.*;

@Slf4j
public final class WorkspaceRepository {

    private static final StatementBinder NO_PARAMS = ps -> {
    };

    private final JdbcTemplate jdbcTemplate;

    public WorkspaceRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = Objects.requireNonNull(jdbcTemplate, "jdbcTemplate");
    }

    public Workspace save(Workspace workspace) {
        Objects.requireNonNull(workspace, "workspace cannot be null");
        Objects.requireNonNull(workspace.id(), "id cannot be null");
        requireNonEmpty(workspace.name(), "name cannot be empty or null");
        Objects.requireNonNull(workspace.createdAt(), "createdAt cannot be null");

        int affected = jdbcTemplate.update(SAVE, insertBinder(workspace));

        requireInserted(affected);
        return workspace;
    }

    public List<Workspace> findAll() {
        return jdbcTemplate.query(GET_ALL, NO_PARAMS, this::extractWorkspaces);
    }

    public Optional<Workspace> findById(String id) {
        Objects.requireNonNull(id, "id");

        return jdbcTemplate.query(GET_BY_ID, bindId(id), this::extractFirstWorkspace);
    }

    public boolean exists(String id) {
        Objects.requireNonNull(id, "id");

        return jdbcTemplate.query(EXISTS_BY_ID, bindId(id), ResultSet::next);
    }

    public Optional<Workspace> update(Workspace workspace) {
        Objects.requireNonNull(workspace, "workspace cannot be null");
        Objects.requireNonNull(workspace.id(), "id");
        Objects.requireNonNull(workspace.name(), "name");

        int affected = jdbcTemplate.update(UPDATE, updateBinder(workspace));
        if (affected == 0) return Optional.empty();

        return findById(workspace.id().toString());
    }

    public boolean deleteById(String id) {
        Objects.requireNonNull(id, "id");

        int affected = jdbcTemplate.update(DELETE_BY_ID, bindId(id));
        return deleted(affected);
    }

    private Optional<Workspace> extractFirstWorkspace(ResultSet rs) throws SQLException {
        return extractWorkspaces(rs).stream().findFirst();
    }

    private List<Workspace> extractWorkspaces(ResultSet rs) throws SQLException {
        Map<UUID, WorkspaceAccumulator> workspaces = new LinkedHashMap<>();

        while (rs.next()) {
            UUID id = UUID.fromString(rs.getString("id"));

            WorkspaceAccumulator workspace = workspaces.get(id);

            if (workspace == null) {
                workspace = new WorkspaceAccumulator(
                    id,
                    rs.getString("name"),
                    rs.getString("description"),
                    Instant.parse(rs.getString("created_at"))
                );

                workspaces.put(id, workspace);
            }

            String sessionId = rs.getString("session_id");

            if (sessionId != null) {
                workspace.addSession(
                    new Workspace.SessionInfo(UUID.fromString(sessionId))
                );
            }
        }

        return workspaces.values().stream()
            .map(WorkspaceAccumulator::build)
            .toList();
    }

    private static StatementBinder insertBinder(Workspace workspace) {
        return ps -> {
            ps.setString(1, workspace.id().toString());
            ps.setString(2, workspace.name());
            ps.setString(3, workspace.description());
            ps.setString(4, workspace.createdAt().toString());
        };
    }

    private static StatementBinder updateBinder(Workspace workspace) {
        return ps -> {
            ps.setString(1, workspace.name());
            ps.setString(2, workspace.description());
            ps.setString(3, workspace.id().toString());
        };
    }

    private static StatementBinder bindId(String id) {
        return ps -> ps.setString(1, id);
    }

    private static void requireInserted(int affected) {
        if (affected != 1) {
            throw new IllegalStateException("Expected to insert one workspace, but inserted " + affected);
        }
    }

    private static boolean deleted(int affected) {
        if (affected > 1) {
            throw new IllegalStateException("Expected to delete at most one workspace, but deleted " + affected);
        }

        return affected != 0;
    }

    private static final class WorkspaceAccumulator {

        private final UUID id;
        private final String name;
        private final String description;
        private final Instant createdAt;
        private final List<Workspace.SessionInfo> sessions = new ArrayList<>();

        private WorkspaceAccumulator(UUID id, String name, String description, Instant createdAt) {
            this.id = id;
            this.name = name;
            this.description = description;
            this.createdAt = createdAt;
        }

        private void addSession(Workspace.SessionInfo session) {
            sessions.add(session);
        }

        private Workspace build() {
            return new Workspace(id, name, description, createdAt, List.copyOf(sessions));
        }
    }

    public void requireNonEmpty(String str, String message) {
        if (str == null || str.isEmpty()) throw new IllegalArgumentException(message);
    }
}

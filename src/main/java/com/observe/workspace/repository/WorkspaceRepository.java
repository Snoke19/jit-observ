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

    public Workspace save(String name, String description) {
        Objects.requireNonNull(name, "name");

        UUID id = UUID.randomUUID();
        Instant now = Instant.now();

        int affected = jdbcTemplate.update(SAVE, insertBinder(id, name, description, now));

        requireInserted(affected);
        return new Workspace(id, name, description, now, List.of());
    }

    public boolean exists(String id) {
        Objects.requireNonNull(id, "id");

        return jdbcTemplate.query(EXISTS_BY_ID, ps -> ps.setString(1, id), ResultSet::next);
    }

    public Optional<Workspace> update(String id, String name, String description) {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(name, "name");

        int affected = jdbcTemplate.update(UPDATE, updateBinder(id, name, description));
        if (affected == 0) return Optional.empty();

        return findById(id);
    }

    public boolean delete(String id) {
        Objects.requireNonNull(id, "id");

        int affected = jdbcTemplate.update(DELETE_BY_ID, ps -> ps.setString(1, id));
        return deleted(affected);
    }

    public Optional<Workspace> findById(String id) {
        Objects.requireNonNull(id, "id");

        return jdbcTemplate.query(
            GET_BY_ID, ps -> ps.setString(1, id), this::extractFirstWorkspace
        );
    }

    public List<Workspace> findAll() {
        return jdbcTemplate.query(GET_ALL, NO_PARAMS, this::extractWorkspaces);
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

    private static StatementBinder insertBinder(UUID id, String name, String description, Instant createdAt) {
        return ps -> {
            ps.setString(1, id.toString());
            ps.setString(2, name);
            ps.setString(3, description);
            ps.setString(4, createdAt.toString());
        };
    }

    private static StatementBinder updateBinder(String id, String name, String description) {
        return ps -> {
            ps.setString(1, name);
            ps.setString(2, description);
            ps.setString(3, id);
        };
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
}


package com.observe.domain.workspace.repository;

import com.observe.domain.workspace.dto.WorkspaceDto;
import com.observe.domain.workspace.model.Workspace;
import com.observe.shared.persistence.jdbc.JdbcTemplate;
import com.observe.shared.persistence.jdbc.StatementBinder;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.util.*;

import static com.observe.domain.workspace.repository.WorkspaceSQL.*;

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
        nameRequireNonBlank(workspace.name());
        Objects.requireNonNull(workspace.createdAt(), "createdAt cannot be null");

        int affected = jdbcTemplate.update(SAVE, insertBinder(workspace));

        requireInserted(affected);
        return workspace;
    }

    public List<WorkspaceDto> findAll() {
        return jdbcTemplate.query(GET_ALL, NO_PARAMS, this::extractWorkspaceDtos);
    }

    public Optional<Workspace> findById(String id) {
        Objects.requireNonNull(id, "id");
        return jdbcTemplate.queryForOptional(GET_BY_ID, bindId(id), this::mapWorkspace);
    }

    public List<UUID> findSessionIdsByWorkspaceId(String workspaceId) {
        Objects.requireNonNull(workspaceId, "workspaceId");
        return jdbcTemplate.queryForList(
            GET_SESSION_IDS_BY_WORKSPACE_ID,
            ps -> ps.setString(1, workspaceId),
            rs -> UUID.fromString(rs.getString("id"))
        );
    }

    public int countSessionsByWorkspaceId(String workspaceId) {
        Objects.requireNonNull(workspaceId, "workspaceId");
        return jdbcTemplate.queryForOptional(
            GET_SESSION_COUNT_BY_WORKSPACE_ID,
            ps -> ps.setString(1, workspaceId),
            rs -> rs.getInt(1)
        ).orElseThrow(() -> new IllegalStateException("Session count query returned no result"));
    }

    public boolean exists(String id) {
        Objects.requireNonNull(id, "id");
        return jdbcTemplate.query(EXISTS_BY_ID, bindId(id), ResultSet::next);
    }

    public Optional<Workspace> update(Workspace workspace) {
        Objects.requireNonNull(workspace, "workspace cannot be null");
        Objects.requireNonNull(workspace.id(), "id");
        nameRequireNonBlank(workspace.name());

        int affected = jdbcTemplate.update(UPDATE, updateBinder(workspace));
        if (affected == 0) return Optional.empty();

        return findById(workspace.id().toString());
    }

    public boolean deleteById(String id) {
        Objects.requireNonNull(id, "id");
        return deleted(jdbcTemplate.update(DELETE_BY_ID, bindId(id)));
    }

    private List<WorkspaceDto> extractWorkspaceDtos(ResultSet rs) throws SQLException {
        List<WorkspaceDto> workspaces = new ArrayList<>();

        while (rs.next()) {
            workspaces.add(new WorkspaceDto(
                UUID.fromString(rs.getString("id")),
                rs.getString("name"),
                rs.getString("description"),
                Instant.parse(rs.getString("created_at")),
                rs.getInt("session_count")
            ));
        }

        // created_at is TEXT, so sort parsed timestamps rather than their serialized strings.
        return workspaces.stream()
            .sorted(Comparator.comparing(WorkspaceDto::createdAt).thenComparing(WorkspaceDto::id))
            .toList();
    }

    private Workspace mapWorkspace(ResultSet rs) throws SQLException {
        return new Workspace(
            UUID.fromString(rs.getString("id")),
            rs.getString("name"),
            rs.getString("description"),
            Instant.parse(rs.getString("created_at"))
        );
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

    private void nameRequireNonBlank(String value) {
        if (value == null || value.isBlank()) throw new IllegalArgumentException("name cannot be empty or null");
    }

}

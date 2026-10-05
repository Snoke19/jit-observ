package com.observe.workspace;

import com.observe.persistence.sqlite.statement.JdbcTemplate;
import com.observe.persistence.sqlite.statement.RepositoryException;
import com.observe.session.Session;
import com.observe.session.SessionRepository;
import lombok.extern.slf4j.Slf4j;
import org.sqlite.SQLiteErrorCode;
import org.sqlite.SQLiteException;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.util.*;

import static com.observe.workspace.WorkspaceSQL.*;

@Slf4j
public final class WorkspaceRepository {

    private final JdbcTemplate jdbcTemplate;
    private final SessionRepository sessionRepository;

    public WorkspaceRepository(JdbcTemplate jdbcTemplate, SessionRepository sessionRepository) {
        this.jdbcTemplate = Objects.requireNonNull(jdbcTemplate, "jdbcTemplate");
        this.sessionRepository = Objects.requireNonNull(sessionRepository, "sessionRepository");
    }

    public Optional<Workspace> save(String name, String description) {
        Objects.requireNonNull(name, "name");

        UUID id = UUID.randomUUID();
        Instant now = Instant.now();

        int affected = jdbcTemplate.update(SAVE, ps -> {
            ps.setString(1, id.toString());
            ps.setString(2, name);
            ps.setString(3, description);
            ps.setString(4, now.toString());
        });

        if (affected != 1) {
            log.error("Failed to save workspace: expected 1 affected row, got {}", affected);
            return Optional.empty();
        }

        log.debug("Workspace saved: id={}", id);
        return Optional.of(new Workspace(id, name, description, now, List.of()));
    }

    public Optional<Workspace> addSession(String workspaceId) {
        if (createSession(workspaceId).isEmpty()) {
            return Optional.empty();
        }
        return findById(workspaceId);
    }

    public Optional<Session> createSession(String workspaceId) {
        Objects.requireNonNull(workspaceId, "workspaceId");

        Session pending = Session.builder()
            .id(UUID.randomUUID().toString())
            .state(Session.State.PENDING)
            .loadedAt(Instant.now())
            .build();

        try {
            if (sessionRepository.save(workspaceId, pending).isEmpty()) {
                return Optional.empty();
            }
        } catch (RepositoryException e) {
            if (isForeignKeyViolation(e)) {
                log.debug("Cannot add session — workspace not found: workspaceId={}, sessionId={}", workspaceId, pending.getId());
            } else {
                log.error("Failed to add session: workspaceId={}, sessionId={}", workspaceId, pending.getId(), e);
            }
            return Optional.empty();
        }

        return Optional.of(pending);
    }

    public Optional<Workspace> update(String id, String name, String description) {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(name, "name");

        int affected = jdbcTemplate.update(UPDATE, ps -> {
            ps.setString(1, name);
            ps.setString(2, description);
            ps.setString(3, id);
        });

        if (affected == 0) {
            log.debug("Workspace not found for update: id={}", id);
            return Optional.empty();
        }

        log.debug("Workspace updated: id={}", id);
        return findById(id);
    }

    public boolean delete(String id) {
        Objects.requireNonNull(id, "id");

        int affected = jdbcTemplate.update(DELETE_BY_ID, ps -> ps.setString(1, id));

        if (affected == 0) {
            log.debug("Workspace not found for delete: id={}", id);
            return false;
        }

        log.debug("Workspace deleted: id={}", id);
        return true;
    }

    public Optional<Workspace> findById(String id) {
        Objects.requireNonNull(id, "id");
        log.debug("Finding workspace by id: {}", id);

        Optional<Workspace> result = jdbcTemplate.query(
            GET_BY_ID,
            ps -> ps.setString(1, id),
            this::mapWorkspace);

        result.ifPresentOrElse(
            w -> log.debug("Workspace loaded: id={}, sessions={}", w.getId(), w.getSessions().size()),
            () -> log.debug("Workspace not found: id={}", id)
        );
        return result;
    }

    public List<Workspace> findAll() {
        log.debug("Finding all workspaces");

        List<Workspace> workspaces = jdbcTemplate.query(
            GET_ALL,
            ps -> {
            },
            this::mapAllWorkspaces).orElse(List.of());

        log.debug("Loaded {} workspace(s)", workspaces.size());
        return workspaces;
    }

    private Workspace mapWorkspace(ResultSet rs) throws SQLException {
        if (!rs.next()) return null;

        UUID id = UUID.fromString(rs.getString("id"));
        String name = rs.getString("name");
        String description = rs.getString("description");
        Instant createdAt = Instant.parse(rs.getString("created_at"));

        List<Workspace.SessionInfo> sessions = new ArrayList<>();
        do {
            String sessionId = rs.getString("session_id");
            if (sessionId != null) {
                sessions.add(new Workspace.SessionInfo(UUID.fromString(sessionId)));
            }
        } while (rs.next());

        return new Workspace(id, name, description, createdAt, List.copyOf(sessions));
    }

    private List<Workspace> mapAllWorkspaces(ResultSet rs) throws SQLException {
        List<Workspace> workspaces = new ArrayList<>();

        UUID currentId = null;
        String currentName = null;
        String currentDescription = null;
        Instant currentCreatedAt = null;
        List<Workspace.SessionInfo> currentSessions = new ArrayList<>();

        while (rs.next()) {
            UUID id = UUID.fromString(rs.getString("id"));

            if (!id.equals(currentId)) {
                if (currentId != null) {
                    workspaces.add(
                        Workspace.builder()
                            .id(currentId)
                            .name(currentName)
                            .description(currentDescription)
                            .createdAt(currentCreatedAt)
                            .sessions(List.copyOf(currentSessions))
                            .build()
                    );
                }

                currentId = id;
                currentName = rs.getString("name");
                currentDescription = rs.getString("description");
                currentCreatedAt = Instant.parse(rs.getString("created_at"));
                currentSessions = new ArrayList<>();
            }

            String sessionId = rs.getString("session_id");

            if (sessionId != null) {
                currentSessions.add(new Workspace.SessionInfo(UUID.fromString(sessionId)));
            }
        }

        if (currentId != null) {
            workspaces.add(
                Workspace.builder()
                    .id(currentId)
                    .name(currentName)
                    .description(currentDescription)
                    .createdAt(currentCreatedAt)
                    .sessions(List.copyOf(currentSessions))
                    .build()
            );
        }

        return workspaces;
    }

    private static boolean isForeignKeyViolation(Throwable t) {
        for (Throwable current = t; current != null; current = current.getCause()) {
            if (current instanceof SQLiteException sqlite
                && sqlite.getResultCode() == SQLiteErrorCode.SQLITE_CONSTRAINT_FOREIGNKEY) {
                return true;
            }
        }
        return false;
    }
}

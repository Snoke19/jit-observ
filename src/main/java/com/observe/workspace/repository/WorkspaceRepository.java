package com.observe.workspace.repository;

import com.observe.session.model.Session;
import com.observe.session.repository.SessionRepository;
import com.observe.shared.persistence.sqlite.statement.JdbcTemplate;
import com.observe.shared.persistence.sqlite.statement.RepositoryException;
import com.observe.shared.persistence.sqlite.statement.StatementBinder;
import com.observe.workspace.model.Workspace;
import lombok.extern.slf4j.Slf4j;
import org.sqlite.SQLiteErrorCode;
import org.sqlite.SQLiteException;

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
            log.error("Workspace save failed — unexpected row count: expected=1, actual={}, name='{}'", affected, name);
            return Optional.empty();
        }

        log.debug("Workspace saved: id={}, name='{}'", id, name);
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

        Session session = Session.builder()
            .id(UUID.randomUUID().toString())
            .workspaceId(workspaceId)
            .state(Session.State.PENDING)
            .createdAt(Instant.now())
            .build();

        try {
            if (sessionRepository.save(session, workspaceId).isEmpty()) {
                log.warn("Session save returned empty without exception: workspaceId={}, sessionId={}", workspaceId, session.getId());
                return Optional.empty();
            }
        } catch (RepositoryException e) {
            if (isForeignKeyViolation(e)) {
                log.debug("Cannot create session — workspace not found: workspaceId={}", workspaceId);
            } else {
                log.error("Failed to create session: workspaceId={}, sessionId={}", workspaceId, session.getId(), e);
            }
            return Optional.empty();
        }

        log.debug("Session created: workspaceId={}, sessionId={}", workspaceId, session.getId());
        return Optional.of(session);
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

        log.debug("Workspace updated: id={}, name='{}'", id, name);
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

        Optional<Workspace> result = jdbcTemplate.query(
            GET_BY_ID,
            ps -> ps.setString(1, id),
            this::mapWorkspace
        );

        result.ifPresentOrElse(
            w -> log.debug("Workspace found: id={}, sessions={}", w.id(), w.sessions().size()),
            () -> log.debug("Workspace not found: id={}", id)
        );

        return result;
    }

    public List<Workspace> findAll() {
        return jdbcTemplate.query(GET_ALL, NO_PARAMS, this::mapAllWorkspaces).orElse(List.of());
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
        Map<UUID, WorkspaceAccumulator> index = new LinkedHashMap<>();

        while (rs.next()) {
            UUID id = UUID.fromString(rs.getString("id"));

            WorkspaceAccumulator acc = index.get(id);
            if (acc == null) {
                acc = new WorkspaceAccumulator(
                    id,
                    rs.getString("name"),
                    rs.getString("description"),
                    Instant.parse(rs.getString("created_at"))
                );
                index.put(id, acc);
            }

            String sessionId = rs.getString("session_id");
            if (sessionId != null) {
                acc.addSession(new Workspace.SessionInfo(UUID.fromString(sessionId)));
            }
        }

        return index.values().stream()
            .map(WorkspaceAccumulator::build)
            .toList();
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

    private static final class WorkspaceAccumulator {

        private final UUID id;
        private final String name;
        private final String description;
        private final Instant createdAt;
        private final List<Workspace.SessionInfo> sessions = new ArrayList<>();

        WorkspaceAccumulator(UUID id, String name, String description, Instant createdAt) {
            this.id = id;
            this.name = name;
            this.description = description;
            this.createdAt = createdAt;
        }

        void addSession(Workspace.SessionInfo session) {
            sessions.add(session);
        }

        Workspace build() {
            return Workspace.builder()
                .id(id)
                .name(name)
                .description(description)
                .createdAt(createdAt)
                .sessions(List.copyOf(sessions))
                .build();
        }
    }
}

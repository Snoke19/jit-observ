package com.observe.session;

import com.observe.shared.persistence.sqlite.statement.JdbcTemplate;
import lombok.extern.slf4j.Slf4j;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

import static com.observe.session.SessionSQL.*;

@Slf4j
public final class SessionRepository {

    private final JdbcTemplate jdbcTemplate;

    public SessionRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = Objects.requireNonNull(jdbcTemplate, "jdbcTemplate");
    }

    public Optional<Session> save(String workspaceId, Session session) {
        Objects.requireNonNull(workspaceId, "workspaceId");
        Objects.requireNonNull(session, "session");
        Objects.requireNonNull(session.getId(), "session.id");
        Objects.requireNonNull(session.getState(), "session.state");
        Objects.requireNonNull(session.getLoadedAt(), "session.loadedAt");

        int affected = jdbcTemplate.update(INSERT, ps -> {
            ps.setString(1, session.getId());
            ps.setString(2, workspaceId);
            ps.setString(3, session.getState().name());
            ps.setString(4, enumName(session.getStatus()));
            ps.setString(5, session.getLoadedAt().toString());
        });

        if (affected != 1) {
            log.error("Failed to save session: expected 1 row, got {} (workspaceId={}, sessionId={})", affected, workspaceId, session.getId());
            return Optional.empty();
        }

        log.debug("Session saved: workspaceId={}, sessionId={}", workspaceId, session.getId());
        return Optional.of(session);
    }

    public Optional<Session> update(Session session) {
        Objects.requireNonNull(session, "session");
        Objects.requireNonNull(session.getId(), "session.id");
        Objects.requireNonNull(session.getState(), "session.state");

        Instant completedAt = session.isDone() ? Instant.now() : null;

        int affected = jdbcTemplate.update(UPDATE, ps -> {
            ps.setString(1, session.getState().name());
            ps.setString(2, enumName(session.getStatus()));
            ps.setString(3, completedAt == null ? null : completedAt.toString());
            ps.setString(4, session.getReportPath());
            if (session.getReportSize() == null) {
                ps.setNull(5, java.sql.Types.INTEGER);
            } else {
                ps.setLong(5, session.getReportSize());
            }
            ps.setString(6, session.getId());
        });

        if (affected == 0) {
            log.debug("Session not found for update: sessionId={}", session.getId());
            return Optional.empty();
        }
        log.debug("Session updated: sessionId={}, state={}", session.getId(), session.getState());
        return Optional.of(session);
    }

    public Optional<Session> findById(String id) {
        Objects.requireNonNull(id, "id");
        log.debug("Finding session by id: {}", id);

        Optional<Session> result = jdbcTemplate.query(
            GET_BY_ID,
            ps -> ps.setString(1, id),
            rs -> rs.next() ? map(rs) : null);

        result.ifPresentOrElse(
            s -> log.debug("Session loaded: id={}, state={}", s.getId(), s.getState()),
            () -> log.debug("Session not found: id={}", id)
        );
        return result;
    }

    public List<Session> findByWorkspaceId(String workspaceId) {
        Objects.requireNonNull(workspaceId, "workspaceId");
        log.debug("Finding sessions for workspace: {}", workspaceId);

        List<Session> sessions = jdbcTemplate.queryForList(
            GET_BY_WORKSPACE,
            ps -> ps.setString(1, workspaceId),
            this::map);

        log.debug("Loaded {} session(s) for workspace {}", sessions.size(), workspaceId);
        return sessions;
    }

    public boolean delete(String id) {
        Objects.requireNonNull(id, "id");

        int affected = jdbcTemplate.update(DELETE_BY_ID, ps -> ps.setString(1, id));

        if (affected == 0) {
            log.debug("Session not found for delete: sessionId={}", id);
            return false;
        }

        log.debug("Session deleted: sessionId={}", id);
        return true;
    }

    private Session map(ResultSet rs) throws SQLException {
        long rawSize = rs.getLong("report_size");
        Long reportSize = rs.wasNull() ? null : rawSize;

        return Session.builder()
            .id(rs.getString("id"))
            .loadedAt(Instant.parse(rs.getString("created_at")))
            .state(Session.State.valueOf(rs.getString("state")))
            .status(parseStatus(rs.getString("status")))
            .reportPath(rs.getString("report_path"))
            .reportSize(reportSize)
            .build();
    }

    private static Session.Status parseStatus(String raw) throws SQLException {
        if (raw == null) return null;
        try {
            return Session.Status.valueOf(raw);
        } catch (IllegalArgumentException e) {
            throw new SQLException("Unknown session status in DB: " + raw, e);
        }
    }

    private static String enumName(Enum<?> value) {
        return value == null ? null : value.name();
    }
}
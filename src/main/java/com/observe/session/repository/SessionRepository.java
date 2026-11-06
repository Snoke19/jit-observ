package com.observe.session.repository;

import com.observe.session.model.Session;
import com.observe.shared.persistence.jdbc.JdbcTemplate;
import com.observe.shared.persistence.jdbc.StatementBinder;
import lombok.extern.slf4j.Slf4j;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

import static com.observe.session.repository.SessionSQL.*;

@Slf4j
public final class SessionRepository {

    private final JdbcTemplate jdbcTemplate;

    public SessionRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = Objects.requireNonNull(jdbcTemplate, "jdbcTemplate");
    }

    public Optional<Session> save(Session session, String workspaceId) {
        validateForSave(session, workspaceId);

        int affected = jdbcTemplate.update(
            INSERT,
            insertBinder(session, workspaceId)
        );

        if (affected != 1) {
            log.error("Failed to save session: expected 1 row, got {} (workspaceId={}, sessionId={})", affected, workspaceId, session.getId());
            return Optional.empty();
        }

        log.debug("Session saved: workspaceId={}, sessionId={}", workspaceId, session.getId());
        return Optional.of(session);
    }

    public Optional<Session> update(Session session) {
        validateForUpdate(session);

        int affected = jdbcTemplate.update(UPDATE, updateBinder(session));
        if (affected == 0) {
            log.debug("Session not found for update: sessionId={}", session.getId());
            return Optional.empty();
        }

        log.debug("Session updated: sessionId={}, state={}", session.getId(), session.getState());
        return Optional.of(session);
    }

    public boolean claimForProcessing(String sessionId, String workspaceId) {
        validateIds(sessionId, workspaceId);

        int affected = jdbcTemplate.update(CLAIM_FOR_PROCESSING, workspaceSessionBinder(sessionId, workspaceId));
        log.debug("Session claim: sessionId={}, workspaceId={}, claimed={}", sessionId, workspaceId, affected == 1);
        return affected == 1;
    }

    public Optional<Session> findByIdAndWorkspaceId(String sessionId, String workspaceId) {
        validateIds(sessionId, workspaceId);

        Optional<Session> result = jdbcTemplate.queryForOptional(
            GET_BY_ID_AND_WORKSPACE, workspaceSessionBinder(sessionId, workspaceId), this::map
        );

        result.ifPresentOrElse(
            session -> log.debug("Session loaded: id={}, state={}", session.getId(), session.getState()),
            () -> log.debug("Session not found in workspace: sessionId={}, workspaceId={}", sessionId, workspaceId)
        );

        return result;
    }

    public List<Session> findByWorkspaceId(String workspaceId) {
        Objects.requireNonNull(workspaceId, "workspaceId");

        List<Session> sessions = jdbcTemplate.queryForList(
            GET_BY_WORKSPACE, ps -> ps.setString(1, workspaceId), this::map
        );
        log.debug("Loaded {} session(s) for workspace {}", sessions.size(), workspaceId);
        return sessions;
    }

    public List<Session> findAll() {
        List<Session> sessions = jdbcTemplate.queryForList(
            GET_ALL,
            ps -> {
            },
            this::map
        );
        log.debug("Loaded {} session(s)", sessions.size());
        return sessions;
    }

    public boolean deleteByIdAndWorkspaceId(String sessionId, String workspaceId) {
        validateIds(sessionId, workspaceId);

        int affected = jdbcTemplate.update(DELETE_BY_ID_AND_WORKSPACE, workspaceSessionBinder(sessionId, workspaceId));
        if (affected == 0) {
            log.debug("Session not found for delete: sessionId={}, workspaceId={}", sessionId, workspaceId);
            return false;
        }

        log.debug("Session deleted: sessionId={}, workspaceId={}", sessionId, workspaceId);
        return true;
    }

    private static void validateForSave(Session session, String workspaceId) {
        Objects.requireNonNull(session, "session");
        Objects.requireNonNull(workspaceId, "workspaceId");
        Objects.requireNonNull(session.getId(), "session.id");
        Objects.requireNonNull(session.getState(), "session.state");
        Objects.requireNonNull(session.getCreatedAt(), "session.createdAt");
    }

    private static void validateForUpdate(Session session) {
        Objects.requireNonNull(session, "session");
        Objects.requireNonNull(session.getId(), "session.id");
        Objects.requireNonNull(session.getState(), "session.state");
    }

    private static void validateIds(String sessionId, String workspaceId) {
        Objects.requireNonNull(sessionId, "sessionId");
        Objects.requireNonNull(workspaceId, "workspaceId");
    }

    private static StatementBinder insertBinder(Session session, String workspaceId) {
        return ps -> {
            ps.setString(1, session.getId().toString());
            ps.setString(2, session.getName());
            ps.setString(3, workspaceId);
            ps.setString(4, session.getState().name());
            ps.setString(5, enumName(session.getStatus()));
            ps.setLong(6, session.getCreatedAt().toEpochMilli());
            setLong(ps, 7, session.getReportFileSize());
        };
    }

    private static StatementBinder updateBinder(Session session) {
        return ps -> {
            ps.setString(1, session.getName());
            ps.setString(2, session.getState().name());
            ps.setString(3, enumName(session.getStatus()));
            setLong(ps, 4, session.getReportFileSize());
            ps.setString(5, session.getId().toString());
        };
    }

    private static StatementBinder workspaceSessionBinder(String sessionId, String workspaceId) {
        return ps -> {
            ps.setString(1, sessionId);
            ps.setString(2, workspaceId);
        };
    }

    private Session map(ResultSet rs) throws SQLException {
        return Session.builder()
            .id(UUID.fromString(rs.getString("id")))
            .name(rs.getString("name"))
            .workspaceId(rs.getString("workspace_id"))
            .state(Session.State.valueOf(rs.getString("state")))
            .status(parseStatus(rs.getString("status")))
            .createdAt(Instant.ofEpochMilli(rs.getLong("created_at")))
            .reportFileSize(getReportSize(rs))
            .build();
    }

    private static Long getReportSize(ResultSet rs) throws SQLException {
        long value = rs.getLong("report_size");
        return rs.wasNull() ? null : value;
    }

    private static void setLong(PreparedStatement ps, int index, Long value) throws SQLException {
        if (value == null) {
            ps.setNull(index, Types.INTEGER);
        } else {
            ps.setLong(index, value);
        }
    }

    private static Session.Status parseStatus(String raw) throws SQLException {
        if (raw == null) return null;

        try {
            return Session.Status.valueOf(raw);
        } catch (IllegalArgumentException e) {
            throw new SQLException("Unknown session status: " + raw, e);
        }
    }

    private static String enumName(Enum<?> value) {
        return value == null ? null : value.name();
    }
}
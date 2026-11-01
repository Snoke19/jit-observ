package com.observe.session.repository;

import com.observe.session.model.Session;
import com.observe.shared.persistence.sqlite.statement.JdbcTemplate;
import lombok.extern.slf4j.Slf4j;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

import static com.observe.session.repository.SessionSQL.*;

@Slf4j
public final class SessionRepository {

    private final JdbcTemplate jdbcTemplate;

    public SessionRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = Objects.requireNonNull(jdbcTemplate, "jdbcTemplate");
    }

    public Optional<Session> save(Session session, String workspaceId) {
        Objects.requireNonNull(session, "session");
        Objects.requireNonNull(workspaceId, "workspaceId");
        Objects.requireNonNull(session.getId(), "session.id");
        Objects.requireNonNull(session.getState(), "session.state");
        Objects.requireNonNull(session.getCreatedAt(), "session.createdAt");

        int affected = jdbcTemplate.update(INSERT, ps -> {
            ps.setString(1, session.getId());
            ps.setString(2, session.getName());
            ps.setString(3, workspaceId);
            ps.setString(4, session.getState().name());
            ps.setString(5, enumName(session.getStatus()));
            ps.setLong(6, session.getCreatedAt().toEpochMilli());
            ps.setString(7, session.getReportPath());
            setLong(ps, 8, session.getReportSize());
        });

        if (affected != 1) {
            log.error("Failed to save session: expected 1 row, got {} (workspaceId={}, sessionId={})", affected, workspaceId, session.getId());
            return Optional.empty();
        }

        log.debug("Session saved: workspaceId={}, sessionId={}", workspaceId, session.getId());
        return Optional.of(session.toBuilder().workspaceId(workspaceId).build());
    }

    public Optional<Session> update(Session session) {
        Objects.requireNonNull(session, "session");
        Objects.requireNonNull(session.getId(), "session.id");
        Objects.requireNonNull(session.getState(), "session.state");

        int affected = jdbcTemplate.update(UPDATE, ps -> {
            ps.setString(1, session.getName());
            ps.setString(2, session.getState().name());
            ps.setString(3, enumName(session.getStatus()));
            ps.setString(4, session.getReportPath());
            setLong(ps, 5, session.getReportSize());
            ps.setString(6, session.getId());
        });

        if (affected == 0) {
            log.debug("Session not found for update: sessionId={}", session.getId());
            return Optional.empty();
        }

        log.debug("Session updated: sessionId={}, state={}", session.getId(), session.getState());
        return Optional.of(session);
    }

    /**
     * Atomically moves a {@code PENDING} or {@code FAILED} session to
     * {@code RUNNING}. The conditional single-statement update guarantees that
     * only one concurrent upload can claim the session.
     *
     * @return true when this caller won the claim
     */
    public boolean claimForProcessing(String sessionId, String workspaceId) {
        Objects.requireNonNull(sessionId, "sessionId");
        Objects.requireNonNull(workspaceId, "workspaceId");

        int affected = jdbcTemplate.update(CLAIM_FOR_PROCESSING, ps -> {
            ps.setString(1, sessionId);
            ps.setString(2, workspaceId);
        });

        log.debug("Session claim: sessionId={}, workspaceId={}, claimed={}", sessionId, workspaceId, affected == 1);
        return affected == 1;
    }

    public Optional<Session> findByIdAndWorkspaceId(String sessionId, String workspaceId) {
        Objects.requireNonNull(sessionId, "sessionId");
        Objects.requireNonNull(workspaceId, "workspaceId");
        log.debug("Finding session by id and workspace: sessionId={}, workspaceId={}", sessionId, workspaceId);

        Optional<Session> result = jdbcTemplate.query(
            GET_BY_ID_AND_WORKSPACE,
            ps -> {
                ps.setString(1, sessionId);
                ps.setString(2, workspaceId);
            },
            rs -> rs.next() ? map(rs) : null);

        result.ifPresentOrElse(
            s -> log.debug("Session loaded: id={}, state={}", s.getId(), s.getState()),
            () -> log.debug("Session not found in workspace: sessionId={}, workspaceId={}", sessionId, workspaceId)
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

    public List<Session> findAll() {
        log.debug("Finding all sessions");

        List<Session> sessions = jdbcTemplate.queryForList(GET_ALL, ps -> {
        }, this::map);

        log.debug("Loaded {} session(s)", sessions.size());
        return sessions;
    }

    public boolean deleteByIdAndWorkspaceId(String sessionId, String workspaceId) {
        Objects.requireNonNull(sessionId, "sessionId");
        Objects.requireNonNull(workspaceId, "workspaceId");

        int affected = jdbcTemplate.update(DELETE_BY_ID_AND_WORKSPACE, ps -> {
            ps.setString(1, sessionId);
            ps.setString(2, workspaceId);
        });

        if (affected == 0) {
            log.debug("Session not found for delete: sessionId={}, workspaceId={}", sessionId, workspaceId);
            return false;
        }

        log.debug("Session deleted: sessionId={}, workspaceId={}", sessionId, workspaceId);
        return true;
    }

    private Session map(ResultSet rs) throws SQLException {
        return Session.builder()
            .id(rs.getString("id"))
            .name(rs.getString("name"))
            .workspaceId(rs.getString("workspace_id"))
            .state(Session.State.valueOf(rs.getString("state")))
            .status(parseStatus(rs.getString("status")))
            .createdAt(Instant.ofEpochMilli(rs.getLong("created_at")))
            .reportPath(rs.getString("report_path"))
            .reportSize(getReportSize(rs))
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
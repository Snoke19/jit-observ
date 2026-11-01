
package com.observe.session;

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

import static com.observe.session.SessionSQL.*;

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

        int affected = jdbcTemplate.update(INSERT, preparedStatement -> {
            preparedStatement.setString(1, session.getId());
            preparedStatement.setString(2, session.getName());
            preparedStatement.setString(3, workspaceId);
            preparedStatement.setString(4, session.getState().name());
            preparedStatement.setString(5, enumName(session.getStatus()));
            setInstant(preparedStatement, session.getCreatedAt());
            preparedStatement.setString(7, session.getReportPath());
            if (session.getReportSize() == null) {
                preparedStatement.setNull(8, Types.INTEGER);
            } else {
                preparedStatement.setLong(8, session.getReportSize());
            }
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

        Session toPersist = session.toBuilder().build();

        int affected = jdbcTemplate.update(UPDATE, preparedStatement -> {
            preparedStatement.setString(1, toPersist.getName());
            preparedStatement.setString(2, toPersist.getState().name());
            preparedStatement.setString(3, enumName(toPersist.getStatus()));
            preparedStatement.setString(4, toPersist.getReportPath());
            if (toPersist.getReportSize() == null) {
                preparedStatement.setNull(5, Types.INTEGER);
            } else {
                preparedStatement.setLong(5, toPersist.getReportSize());
            }
            preparedStatement.setString(6, toPersist.getId());
        });

        if (affected == 0) {
            log.debug("Session not found for update: sessionId={}", toPersist.getId());
            return Optional.empty();
        }
        log.debug("Session updated: sessionId={}, state={}", toPersist.getId(), toPersist.getState());
        return Optional.of(toPersist);
    }

    public List<Session> findAll() {
        log.debug("Finding all sessions");

        List<Session> sessions = jdbcTemplate.queryForList(GET_ALL, ps -> {
        }, this::map);

        log.debug("Loaded {} session(s)", sessions.size());
        return sessions;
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

    public boolean deleteByIdAndWorkspaceId(String sessionId, String workspaceId) {
        Objects.requireNonNull(sessionId, "sessionId");
        Objects.requireNonNull(workspaceId, "workspaceId");

        int affected = jdbcTemplate.update(DELETE_BY_ID_AND_WORKSPACE, ps -> {
            ps.setString(1, sessionId);
            ps.setString(2, workspaceId);
        });

        if (affected == 0) {
            log.debug("Session not found for delete in workspace: sessionId={}, workspaceId={}", sessionId, workspaceId);
            return false;
        }

        log.debug("Session deleted: sessionId={}, workspaceId={}", sessionId, workspaceId);
        return true;
    }

    private Session map(ResultSet resultSet) throws SQLException {
        long rawSize = resultSet.getLong("report_size");
        Long reportSize = resultSet.wasNull() ? null : rawSize;

        return Session.builder()
            .id(resultSet.getString("id"))
            .name(resultSet.getString("name"))
            .workspaceId(resultSet.getString("workspace_id"))
            .state(Session.State.valueOf(resultSet.getString("state")))
            .status(parseStatus(resultSet.getString("status")))
            .createdAt(getInstant(resultSet))
            .reportPath(resultSet.getString("report_path"))
            .reportSize(reportSize)
            .build();
    }

    private static Instant getInstant(ResultSet resultSet) throws SQLException {
        long timestamp = resultSet.getLong("created_at");
        return resultSet.wasNull() ? null : Instant.ofEpochMilli(timestamp);
    }

    private static void setInstant(PreparedStatement preparedStatement, Instant instant) throws SQLException {
        if (instant == null) {
            preparedStatement.setNull(6, Types.INTEGER);
        } else {
            preparedStatement.setLong(6, instant.toEpochMilli());
        }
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
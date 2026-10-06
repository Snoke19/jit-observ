package com.observe.session;

import com.observe.session.model.Session;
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

        int affected = jdbcTemplate.update(INSERT, preparedStatement -> {
            preparedStatement.setString(1, session.getId());
            preparedStatement.setString(2, session.getName());
            preparedStatement.setString(3, workspaceId);
            preparedStatement.setString(4, session.getState().name());
            preparedStatement.setString(5, enumName(session.getStatus()));
            preparedStatement.setString(6, instantStr(firstNonNull(session.getCreatedAt(), session.getLoadedAt())));
            preparedStatement.setString(7, instantStr(session.getCompletedAt()));
            preparedStatement.setString(8, instantStr(session.getLoadedAt()));
            preparedStatement.setString(9, session.getReportPath());
            if (session.getReportSize() == null) {
                preparedStatement.setNull(10, java.sql.Types.INTEGER);
            } else {
                preparedStatement.setLong(10, session.getReportSize());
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

        // completedAt is derived from state: DONE => now (keep explicit value if set), else NULL.
        Instant completedAt = session.isDone()
            ? (session.getCompletedAt() != null ? session.getCompletedAt() : Instant.now())
            : null;
        Session toPersist = session.toBuilder().completedAt(completedAt).build();

        int affected = jdbcTemplate.update(UPDATE, preparedStatement -> {
            preparedStatement.setString(1, toPersist.getName());
            preparedStatement.setString(2, toPersist.getState().name());
            preparedStatement.setString(3, enumName(toPersist.getStatus()));
            preparedStatement.setString(4, instantStr(toPersist.getCompletedAt()));
            preparedStatement.setString(5, toPersist.getReportPath());
            if (toPersist.getReportSize() == null) {
                preparedStatement.setNull(6, java.sql.Types.INTEGER);
            } else {
                preparedStatement.setLong(6, toPersist.getReportSize());
            }
            preparedStatement.setString(7, toPersist.getId());
        });

        if (affected == 0) {
            log.debug("Session not found for update: sessionId={}", toPersist.getId());
            return Optional.empty();
        }
        log.debug("Session updated: sessionId={}, state={}", toPersist.getId(), toPersist.getState());
        return Optional.of(toPersist);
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

        List<Session> sessions = jdbcTemplate.queryForList(
            GET_ALL,
            ps -> {
            },
            this::map);

        log.debug("Loaded {} session(s)", sessions.size());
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
            .createdAt(parseInstant(resultSet.getString("created_at")))
            .completedAt(parseInstant(resultSet.getString("completed_at")))
            .loadedAt(parseInstant(resultSet.getString("loaded_at")))
            .reportPath(resultSet.getString("report_path"))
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

    private static String instantStr(Instant value) {
        return value == null ? null : value.toString();
    }

    private static Instant parseInstant(String raw) {
        return raw == null ? null : Instant.parse(raw);
    }

    private static Instant firstNonNull(Instant a, Instant b) {
        return a != null ? a : b;
    }
}
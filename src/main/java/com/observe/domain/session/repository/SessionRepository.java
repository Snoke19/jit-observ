package com.observe.domain.session.repository;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.observe.domain.session.model.Session;
import com.observe.shared.persistence.PersistenceException;
import com.observe.shared.persistence.PersistenceUnexpectedResultException;
import com.observe.shared.persistence.jdbc.JdbcTemplate;
import com.observe.shared.persistence.jdbc.StatementBinder;

import java.io.IOException;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

import static com.observe.domain.session.repository.SessionSQL.*;

public final class SessionRepository {

    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final TypeReference<List<String>> CLASS_LOCATIONS_TYPE = new TypeReference<>() {
    };

    private final JdbcTemplate jdbcTemplate;

    public SessionRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = Objects.requireNonNull(jdbcTemplate, "jdbcTemplate");
    }

    public Session save(Session session, String workspaceId) {
        validateForSave(session, workspaceId);

        int affected = jdbcTemplate.update(INSERT, insertBinder(session, workspaceId));
        if (affected != 1) {
            throw new PersistenceUnexpectedResultException("Expected to insert 1 session row, but affected " + affected);
        }
        return session;
    }

    public Optional<Session> update(Session session) {
        validateForUpdate(session);

        int affected = jdbcTemplate.update(UPDATE, updateBinder(session));
        if (affected == 0) {
            return Optional.empty();
        }
        if (affected != 1) {
            throw new PersistenceUnexpectedResultException("Expected to update at most 1 session row, but affected " + affected);
        }

        return Optional.of(session);
    }

    public Optional<Session> findByIdAndWorkspaceId(String sessionId, String workspaceId) {
        validateIds(sessionId, workspaceId);

        return jdbcTemplate.queryForOptional(GET_BY_ID_AND_WORKSPACE, workspaceSessionId(sessionId, workspaceId), this::map);
    }

    public List<Session> findByWorkspaceId(String workspaceId) {
        Objects.requireNonNull(workspaceId, "workspaceId");

        return jdbcTemplate.queryForList(GET_BY_WORKSPACE, workspaceId(workspaceId), this::map);
    }

    public List<Session> findAll() {
        return jdbcTemplate.queryForList(GET_ALL, this::map);
    }

    public boolean deleteByIdAndWorkspaceId(String sessionId, String workspaceId) {
        validateIds(sessionId, workspaceId);

        int affected = jdbcTemplate.update(DELETE_BY_ID_AND_WORKSPACE, workspaceSessionId(sessionId, workspaceId));
        if (affected > 1) {
            throw new PersistenceUnexpectedResultException("Expected to delete at most 1 session row, but affected " + affected);
        }
        return affected != 0;
    }

    private static void validateForSave(Session session, String workspaceId) {
        Objects.requireNonNull(session, "session");
        Objects.requireNonNull(workspaceId, "workspaceId");
        Objects.requireNonNull(session.getName(), "session.name");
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
            ps.setString(8, writeClassLocations(session.getClassLocations()));
        };
    }

    private static StatementBinder updateBinder(Session session) {
        return ps -> {
            ps.setString(1, session.getName());
            ps.setString(2, session.getState().name());
            ps.setString(3, enumName(session.getStatus()));
            setLong(ps, 4, session.getReportFileSize());
            ps.setString(5, writeClassLocations(session.getClassLocations()));
            ps.setString(6, session.getId().toString());
        };
    }

    private static StatementBinder workspaceSessionId(String sessionId, String workspaceId) {
        return ps -> {
            ps.setString(1, sessionId);
            ps.setString(2, workspaceId);
        };
    }

    private static StatementBinder workspaceId(String workspaceId) {
        return ps -> ps.setString(1, workspaceId);
    }

    private static String writeClassLocations(List<String> classLocations) {
        try {
            return MAPPER.writeValueAsString(classLocations == null ? List.of() : classLocations);
        } catch (JsonProcessingException e) {
            throw new PersistenceException("Failed to serialize class locations", e);
        }
    }

    private static List<String> readClassLocations(String json) {
        if (json == null || json.isBlank()) return List.of();

        try {
            return List.copyOf(MAPPER.readValue(json, CLASS_LOCATIONS_TYPE));
        } catch (IOException e) {
            throw new PersistenceException("Failed to deserialize class locations", e);
        }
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
            .classLocations(readClassLocations(rs.getString("class_locations")))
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

package com.observe.shared.persistence.jdbc;

import com.observe.shared.persistence.PersistenceAccessException;
import com.observe.shared.persistence.PersistenceException;
import com.observe.shared.persistence.PersistenceExceptionTranslator;
import lombok.extern.slf4j.Slf4j;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

@Slf4j
public final class JdbcTemplate {

    private static final StatementBinder NO_PARAMS = ps -> {
    };

    private final ConnectionProvider connections;
    private final PersistenceExceptionTranslator exceptionTranslator;

    public JdbcTemplate(ConnectionProvider connections) {
        this(connections, connections.exceptionTranslator());
    }

    public JdbcTemplate(ConnectionProvider connections, PersistenceExceptionTranslator exceptionTranslator) {
        this.connections = Objects.requireNonNull(connections, "connections");
        this.exceptionTranslator = Objects.requireNonNull(exceptionTranslator, "exceptionTranslator");
    }

    public int update(String sql, StatementBinder binder) {
        try {
            return connections.withConnection(connection -> update(connection, sql, binder));
        } catch (SQLException e) {
            throw connectionFailure("SQL update", sql, e);
        }
    }

    public int[] batchUpdate(String sql, List<StatementBinder> binders) {
        Objects.requireNonNull(binders, "binders");
        if (binders.isEmpty()) {
            return new int[0];
        }

        try {
            return connections.withConnection(connection -> batchUpdate(connection, sql, binders));
        } catch (SQLException e) {
            throw connectionFailure("SQL batch update", sql, e);
        }
    }

    private int[] batchUpdate(Connection connection, String sql, List<StatementBinder> binders) {
        Objects.requireNonNull(connection, "connection");
        Objects.requireNonNull(sql, "sql");

        log.debug("Executing SQL batch [{}] with {} statement(s)", inline(sql), binders.size());

        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            for (StatementBinder binder : binders) {
                Objects.requireNonNull(binder, "binder");
                binder.bind(statement);
                statement.addBatch();
            }

            int[] affectedRows = statement.executeBatch();
            log.debug("SQL batch update affected {} statement(s)", affectedRows.length);
            return affectedRows;
        } catch (SQLException e) {
            throw failure("SQL batch update failed", sql, e);
        }
    }

    private int update(Connection connection, String sql, StatementBinder binder) {
        try (PreparedStatement statement = prepare(connection, sql, binder)) {
            int affectedRows = statement.executeUpdate();

            log.debug("SQL update affected {} row(s)", affectedRows);

            return affectedRows;
        } catch (SQLException e) {
            throw failure("SQL update failed", sql, e);
        }
    }

    public <T> List<T> queryForList(String sql, RowMapper<T> mapper) {
        return queryForList(sql, NO_PARAMS, mapper);
    }

    public <T> List<T> queryForList(String sql, StatementBinder binder, RowMapper<T> mapper) {
        return query(sql, binder, listExtractor(mapper));
    }

    public <T> Optional<T> queryForOptional(String sql, StatementBinder binder, RowMapper<T> mapper) {
        return query(sql, binder, optionalExtractor(mapper));
    }

    public <T> T query(String sql, StatementBinder binder, ResultSetExtractor<T> extractor) {
        try {
            return connections.withConnection(connection -> query(connection, sql, binder, extractor));
        } catch (SQLException e) {
            throw connectionFailure("SQL query", sql, e);
        }
    }

    private <T> T query(Connection connection, String sql, StatementBinder binder, ResultSetExtractor<T> extractor) {
        Objects.requireNonNull(extractor, "extractor");

        try (PreparedStatement statement = prepare(connection, sql, binder); ResultSet resultSet = statement.executeQuery()) {
            T result = extractor.extract(resultSet);

            log.debug("SQL query returned {}", result == null ? "no result" : "a result");

            return result;
        } catch (SQLException e) {
            throw failure("SQL query failed", sql, e);
        }
    }

    private static <T> ResultSetExtractor<List<T>> listExtractor(RowMapper<T> mapper) {
        Objects.requireNonNull(mapper, "mapper");

        return rs -> {
            List<T> results = new ArrayList<>();
            while (rs.next()) {
                results.add(mapper.map(rs));
            }
            return results;
        };
    }

    private static <T> ResultSetExtractor<Optional<T>> optionalExtractor(RowMapper<T> mapper) {
        Objects.requireNonNull(mapper, "mapper");
        return rs -> rs.next() ? Optional.ofNullable(mapper.map(rs)) : Optional.empty();
    }

    private PreparedStatement prepare(Connection connection, String sql, StatementBinder binder) throws SQLException {
        Objects.requireNonNull(connection, "connection");
        Objects.requireNonNull(sql, "sql");
        Objects.requireNonNull(binder, "binder");

        log.debug("Executing SQL [{}]", inline(sql));

        PreparedStatement statement = connection.prepareStatement(sql);
        try {
            binder.bind(statement);
            return statement;
        } catch (SQLException | RuntimeException e) {
            try {
                statement.close();
            } catch (SQLException closeError) {
                e.addSuppressed(closeError);
            }
            throw e;
        }
    }

    private PersistenceException failure(String message, String sql, SQLException cause) {
        return exceptionTranslator.translate(message + ": " + inline(sql), cause);
    }

    private static PersistenceAccessException connectionFailure(String operation, String sql, SQLException cause) {
        String message = cause instanceof ConnectionCloseException
            ? "Failed to close connection after " + operation
            : "Failed to acquire connection for " + operation;
        return new PersistenceAccessException(message + ": " + inline(sql), cause);
    }

    private static String inline(String sql) {
        return sql == null ? "" : sql.replaceAll("\\s+", " ").strip();
    }
}

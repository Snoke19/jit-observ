package com.observe.persistence.sqlite.statement;

import com.observe.persistence.sqlite.SqliteDataSource;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

public final class JdbcTemplate {

    private final SqliteDataSource dataSource;

    public JdbcTemplate(SqliteDataSource dataSource) {
        this.dataSource = Objects.requireNonNull(dataSource, "dataSource");
    }

    public int update(String sql, StatementBinder binder) {
        try (Connection connection = dataSource.openConnection()) {
            return update(connection, sql, binder);
        } catch (SQLException e) {
            throw new RepositoryException("Failed to acquire connection for update", e);
        }
    }

    public <T> List<T> queryForList(String sql, StatementBinder binder, RowMapper<T> mapper) {
        try (Connection connection = dataSource.openConnection()) {
            return queryForList(connection, sql, binder, mapper);
        } catch (SQLException e) {
            throw new RepositoryException("Failed to acquire connection for query", e);
        }
    }

    public <T> Optional<T> query(String sql, StatementBinder binder, ResultSetExtractor<T> extractor) {
        try (Connection connection = dataSource.openConnection()) {
            return Optional.ofNullable(query(connection, sql, binder, extractor));
        } catch (SQLException e) {
            throw new RepositoryException("Failed to acquire connection for query", e);
        }
    }

    public int update(Connection connection, String sql, StatementBinder binder) {
        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            binder.bind(ps);
            return ps.executeUpdate();
        } catch (SQLException e) {
            throw new RepositoryException("Update failed: " + sql, e);
        }
    }

    public <T> List<T> queryForList(Connection connection, String sql, StatementBinder binder, RowMapper<T> mapper) {
        return query(connection, sql, binder, rs -> {
            List<T> result = new ArrayList<>();
            while (rs.next()) {
                result.add(mapper.map(rs));
            }
            return result;
        });
    }

    public <T> T query(Connection connection, String sql, StatementBinder binder, ResultSetExtractor<T> extractor) {
        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            binder.bind(ps);
            try (ResultSet rs = ps.executeQuery()) {
                return extractor.extract(rs);
            }
        } catch (SQLException e) {
            throw new RepositoryException("Query failed: " + sql, e);
        }
    }
}

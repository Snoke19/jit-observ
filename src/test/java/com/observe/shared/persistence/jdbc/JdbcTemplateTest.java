package com.observe.shared.persistence.jdbc;

import com.observe.shared.persistence.sqlite.SqliteDataSource;
import org.junit.jupiter.api.Test;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.Optional;
import java.util.function.Function;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

class JdbcTemplateTest {

    private final SqliteDataSource dataSource = mock(SqliteDataSource.class);
    private final Connection connection = mock(Connection.class);
    private final PreparedStatement statement = mock(PreparedStatement.class);
    private final ResultSet resultSet = mock(ResultSet.class);
    private final JdbcTemplate jdbc = new JdbcTemplate(providerFor(dataSource));

    private static ConnectionProvider providerFor(SqliteDataSource source) {
        return new ConnectionProvider() {
            @Override
            public <T> T withConnection(Function<Connection, T> work) throws SQLException {
                try (Connection connection = source.openConnection()) {
                    return work.apply(connection);
                }
            }
        };
    }

    @Test
    void update_executes_binds_and_closes_all_resources() throws Exception {
        when(dataSource.openConnection()).thenReturn(connection);
        when(connection.prepareStatement("UPDATE t SET v = ?")).thenReturn(statement);
        when(statement.executeUpdate()).thenReturn(1);

        int affected = jdbc.update("UPDATE t SET v = ?", ps -> ps.setString(1, "value"));

        assertThat(affected).isEqualTo(1);
        verify(statement).setString(1, "value");
        verify(statement).close();
        verify(connection).close();
    }

    @Test
    void queryForList_returns_empty_list_when_result_set_is_empty() throws Exception {
        stubQuery();

        List<String> result = jdbc.queryForList("SELECT id FROM t", ps -> {
        }, rs -> rs.getString("id"));

        assertThat(result).isEmpty();
        verify(resultSet).close();
        verify(statement).close();
        verify(connection).close();
        verify(resultSet, never()).getString("id");
    }

    @Test
    void queryForOptional_returns_empty_when_result_set_is_empty() throws Exception {
        stubQuery();

        Optional<String> result = jdbc.queryForOptional("SELECT id FROM t", ps -> {
        }, rs -> rs.getString("id"));

        assertThat(result).isEmpty();
        verify(connection).close();
    }

    @Test
    void query_extractor_controls_iteration() throws Exception {
        stubQuery();
        when(resultSet.next()).thenReturn(true, true, false);
        when(resultSet.getString("id")).thenReturn("a", "b");

        StringBuilder extracted = jdbc.query("SELECT id FROM t", ps -> {
        }, rs -> {
            StringBuilder values = new StringBuilder();

            while (rs.next()) {
                values.append(rs.getString("id"));
            }

            return values;
        });

        assertThat(extracted.toString()).isEqualTo("ab");
    }

    @Test
    void sql_failure_is_translated_and_connection_is_still_closed() throws Exception {
        when(dataSource.openConnection()).thenReturn(connection);
        when(connection.prepareStatement(anyString())).thenThrow(new SQLException("database is gone"));

        assertThatThrownBy(() -> jdbc.update("UPDATE t SET v = 1", ps -> {
        }))
            .isInstanceOf(JdbcException.class)
            .hasMessageContaining("SQL update failed")
            .hasCauseInstanceOf(SQLException.class);

        verify(connection).close();
    }

    @Test
    void connection_acquisition_failure_is_translated_to_jdbc_exception() throws Exception {
        when(dataSource.openConnection()).thenThrow(new SQLException("cannot connect"));

        assertThatThrownBy(() -> jdbc.queryForList("SELECT 1", ps -> {
        }, rs -> rs.getInt(1)))
            .isInstanceOf(JdbcException.class)
            .hasMessageContaining("Failed to acquire connection for SQL query")
            .hasCauseInstanceOf(SQLException.class);
    }

    @Test
    void connection_close_failure_is_distinguished_from_acquisition_failure() throws Exception {
        when(dataSource.openConnection()).thenReturn(connection);
        when(connection.prepareStatement(anyString())).thenReturn(statement);
        when(statement.executeUpdate()).thenReturn(1);
        doThrow(new SQLException("close failed")).when(connection).close();
        ConnectionProvider closeFailingProvider = new ConnectionProvider() {
            @Override
            public <T> T withConnection(Function<Connection, T> work) throws SQLException {
                T result = work.apply(connection);
                try {
                    connection.close();
                } catch (SQLException closeFailure) {
                    throw new ConnectionCloseException("Failed to close connection", closeFailure);
                }
                return result;
            }
        };
        JdbcTemplate closeFailingJdbc = new JdbcTemplate(closeFailingProvider);

        assertThatThrownBy(() -> closeFailingJdbc.update("UPDATE t SET v = 1", ps -> {
        }))
            .isInstanceOf(JdbcException.class)
            .hasMessageContaining("Failed to close connection after SQL update")
            .hasCauseInstanceOf(SQLException.class);

        verify(statement).executeUpdate();
    }

    @Test
    void binding_failure_closes_the_statement_and_preserves_the_original_cause() throws Exception {
        when(dataSource.openConnection()).thenReturn(connection);
        when(connection.prepareStatement(anyString())).thenReturn(statement);
        SQLException bindFailure = new SQLException("bad parameter");
        doThrow(bindFailure).when(statement).setString(1, "bad");

        assertThatThrownBy(() -> jdbc.update("UPDATE t SET v = ?", ps -> ps.setString(1, "bad")))
            .isInstanceOf(JdbcException.class)
            .hasCause(bindFailure);

        verify(statement).close();
        verify(connection).close();
    }

    @Test
    void runtime_binding_failure_is_not_hidden_and_statement_is_closed() throws Exception {
        when(dataSource.openConnection()).thenReturn(connection);
        when(connection.prepareStatement(anyString())).thenReturn(statement);

        assertThatThrownBy(() -> jdbc.update("UPDATE t SET v = ?", ps -> {
            throw new IllegalStateException("binder bug");
        }))
            .isInstanceOf(IllegalStateException.class)
            .hasMessage("binder bug");

        verify(statement).close();
        verify(connection).close();
    }

    @Test
    void checked_mapper_failure_is_translated_and_closes_jdbc_resources() throws Exception {
        stubQuery();
        SQLException mapperFailure = new SQLException("mapper failed");

        assertThatThrownBy(() -> jdbc.query("SELECT id FROM t", ps -> {
        }, rs -> {
            throw mapperFailure;
        }))
            .isInstanceOf(JdbcException.class)
            .hasMessageContaining("SQL query failed")
            .hasCause(mapperFailure);

        verify(resultSet).close();
        verify(statement).close();
        verify(connection).close();
    }

    @Test
    void runtime_mapper_failure_is_preserved_and_closes_jdbc_resources() throws Exception {
        stubQuery();
        IllegalStateException mapperFailure = new IllegalStateException("mapper failed");

        assertThatThrownBy(() -> jdbc.query("SELECT id FROM t", ps -> {
        }, rs -> {
            throw mapperFailure;
        })).isSameAs(mapperFailure);

        verify(resultSet).close();
        verify(statement).close();
        verify(connection).close();
    }

    /**
     * Stubs a query that returns the shared {@link #resultSet} field, with no rows by default.
     */
    private void stubQuery() throws SQLException {
        when(dataSource.openConnection()).thenReturn(connection);
        when(connection.prepareStatement("SELECT id FROM t")).thenReturn(statement);
        when(statement.executeQuery()).thenReturn(resultSet);
        when(resultSet.next()).thenReturn(false);
    }
}

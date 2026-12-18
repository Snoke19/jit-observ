package com.observe.shared.persistence.jdbc;

import com.observe.shared.persistence.PersistenceAccessException;
import com.observe.shared.persistence.PersistenceConstraintViolationException;
import com.observe.shared.persistence.PersistenceConstraintViolationException.Type;
import com.observe.shared.persistence.PersistenceExceptionTranslator;
import com.observe.shared.persistence.sqlite.SqliteExceptionTranslator;
import org.junit.jupiter.api.Test;
import org.sqlite.SQLiteErrorCode;
import org.sqlite.SQLiteException;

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

    private final Connection connection = mock(Connection.class);
    private final PreparedStatement statement = mock(PreparedStatement.class);
    private final ResultSet resultSet = mock(ResultSet.class);
    private final PersistenceExceptionTranslator sqliteTranslator = new SqliteExceptionTranslator();

    private final ConnectionProvider provider = new ConnectionProvider() {
        @Override
        public <T> T withConnection(Function<Connection, T> work) throws SQLException {
            try {
                return work.apply(connection);
            } finally {
                connection.close();
            }
        }
    };

    private final JdbcTemplate jdbc = new JdbcTemplate(provider, sqliteTranslator);

    @Test
    void update_executes_binds_and_closes_all_resources() throws Exception {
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
    void sql_execution_failure_becomes_persistence_access_exception_and_closes_connection() throws Exception {
        SQLException cause = new SQLException("database is gone");
        when(connection.prepareStatement(anyString())).thenThrow(cause);

        assertThatThrownBy(() -> jdbc.update("UPDATE t SET v = 1", ps -> {
        }))
            .isInstanceOf(PersistenceAccessException.class)
            .hasMessageContaining("SQL update failed")
            .hasCause(cause);

        verify(connection).close();
    }

    @Test
    void connection_acquisition_failure_becomes_persistence_access_exception() {
        SQLException cause = new SQLException("cannot connect");
        ConnectionProvider failingProvider = new ConnectionProvider() {
            @Override
            public <T> T withConnection(Function<Connection, T> work) throws SQLException {
                throw cause;
            }
        };
        JdbcTemplate failingJdbc = new JdbcTemplate(failingProvider, sqliteTranslator);

        assertThatThrownBy(() -> failingJdbc.queryForList("SELECT 1", ps -> {
        }, rs -> rs.getInt(1)))
            .isInstanceOf(PersistenceAccessException.class)
            .hasMessageContaining("Failed to acquire connection for SQL query")
            .hasCause(cause);
    }

    @Test
    void connection_closing_failure_becomes_persistence_access_exception() throws Exception {
        when(connection.prepareStatement(anyString())).thenReturn(statement);
        when(statement.executeUpdate()).thenReturn(1);
        SQLException closeError = new SQLException("close failed");
        ConnectionProvider closeFailingProvider = new ConnectionProvider() {
            @Override
            public <T> T withConnection(Function<Connection, T> work) throws SQLException {
                T result = work.apply(connection);
                throw new ConnectionCloseException("Failed to close connection", closeError);
            }
        };
        JdbcTemplate closeFailingJdbc = new JdbcTemplate(closeFailingProvider, sqliteTranslator);

        assertThatThrownBy(() -> closeFailingJdbc.update("UPDATE t SET v = 1", ps -> {
        }))
            .isInstanceOf(PersistenceAccessException.class)
            .hasMessageContaining("Failed to close connection after SQL update")
            .hasCauseInstanceOf(ConnectionCloseException.class)
            .getCause()
            .hasCause(closeError);

        verify(statement).executeUpdate();
    }

    @Test
    void binding_sql_failure_closes_statement_and_preserves_cause() throws Exception {
        when(connection.prepareStatement(anyString())).thenReturn(statement);
        SQLException bindFailure = new SQLException("bad parameter");
        doThrow(bindFailure).when(statement).setString(1, "bad");

        assertThatThrownBy(() -> jdbc.update("UPDATE t SET v = ?", ps -> ps.setString(1, "bad")))
            .isInstanceOf(PersistenceAccessException.class)
            .hasCause(bindFailure);

        verify(statement).close();
        verify(connection).close();
    }

    @Test
    void runtime_binding_failure_is_not_wrapped_and_statement_is_closed() throws Exception {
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
    void checked_mapper_failure_becomes_persistence_access_exception_and_closes_resources() throws Exception {
        stubQuery();
        SQLException mapperFailure = new SQLException("mapper failed");

        assertThatThrownBy(() -> jdbc.query("SELECT id FROM t", ps -> {
        }, rs -> {
            throw mapperFailure;
        }))
            .isInstanceOf(PersistenceAccessException.class)
            .hasMessageContaining("SQL query failed")
            .hasCause(mapperFailure);

        verify(resultSet).close();
        verify(statement).close();
        verify(connection).close();
    }

    @Test
    void runtime_mapper_failure_is_not_wrapped_and_closes_resources() throws Exception {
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

    @Test
    void sqlite_unique_constraint_violation_is_translated_correctly() throws Exception {
        assertConstraintTranslation(SQLiteErrorCode.SQLITE_CONSTRAINT_UNIQUE, Type.UNIQUE);
        assertConstraintTranslation(SQLiteErrorCode.SQLITE_CONSTRAINT_PRIMARYKEY, Type.UNIQUE);
    }

    @Test
    void sqlite_foreign_key_constraint_violation_is_translated_correctly() throws Exception {
        assertConstraintTranslation(SQLiteErrorCode.SQLITE_CONSTRAINT_FOREIGNKEY, Type.FOREIGN_KEY);
    }

    @Test
    void sqlite_not_null_constraint_violation_is_translated_correctly() throws Exception {
        assertConstraintTranslation(SQLiteErrorCode.SQLITE_CONSTRAINT_NOTNULL, Type.NOT_NULL);
    }

    @Test
    void sqlite_check_constraint_violation_is_translated_correctly() throws Exception {
        assertConstraintTranslation(SQLiteErrorCode.SQLITE_CONSTRAINT_CHECK, Type.CHECK);
    }

    @Test
    void sqlite_unknown_constraint_violation_is_translated_correctly() throws Exception {
        assertConstraintTranslation(SQLiteErrorCode.SQLITE_CONSTRAINT, Type.UNKNOWN);
        assertConstraintTranslation(SQLiteErrorCode.SQLITE_CONSTRAINT_TRIGGER, Type.UNKNOWN);
    }

    @Test
    void suppressed_exceptions_preserved_when_resource_cleanup_fails() throws Exception {
        when(connection.prepareStatement(anyString())).thenReturn(statement);
        SQLException execFailure = new SQLException("exec failure");
        when(statement.executeUpdate()).thenThrow(execFailure);
        SQLException closeFailure = new SQLException("close failure");
        doThrow(closeFailure).when(statement).close();

        assertThatThrownBy(() -> jdbc.update("UPDATE t SET v = 1", ps -> {
        }))
            .isInstanceOf(PersistenceAccessException.class)
            .hasCause(execFailure);

        assertThat(execFailure.getSuppressed()).contains(closeFailure);
    }

    @Test
    void single_arg_constructor_uses_providers_exception_translator() throws Exception {
        ConnectionProvider mockProvider = mock(ConnectionProvider.class);
        when(mockProvider.exceptionTranslator()).thenReturn(sqliteTranslator);
        when(mockProvider.withConnection(any())).thenAnswer(invocation -> {
            Function<Connection, Object> work = invocation.getArgument(0);
            return work.apply(connection);
        });
        when(connection.prepareStatement(anyString())).thenReturn(statement);
        SQLiteException sqliteException = new SQLiteException("constraint failed", SQLiteErrorCode.SQLITE_CONSTRAINT_UNIQUE);
        doThrow(sqliteException).when(statement).executeUpdate();

        JdbcTemplate template = new JdbcTemplate(mockProvider);

        assertThatThrownBy(() -> template.update("INSERT INTO t VALUES (1)", ps -> {
        }))
            .isInstanceOf(PersistenceConstraintViolationException.class);

        verify(mockProvider).exceptionTranslator();
    }

    @Test
    void update_connection_acquisition_failure_becomes_persistence_access_exception() {
        SQLException cause = new SQLException("cannot connect");
        ConnectionProvider failingProvider = new ConnectionProvider() {
            @Override
            public <T> T withConnection(Function<Connection, T> work) throws SQLException {
                throw cause;
            }
        };
        JdbcTemplate failingJdbc = new JdbcTemplate(failingProvider, sqliteTranslator);

        assertThatThrownBy(() -> failingJdbc.update("UPDATE t SET v = 1", ps -> {
        }))
            .isInstanceOf(PersistenceAccessException.class)
            .hasMessageContaining("Failed to acquire connection for SQL update")
            .hasCause(cause);
    }

    @Test
    void query_connection_closing_failure_becomes_persistence_access_exception() throws Exception {
        stubQuery();
        SQLException closeError = new SQLException("close failed");
        ConnectionProvider closeFailingProvider = new ConnectionProvider() {
            @Override
            public <T> T withConnection(Function<Connection, T> work) throws SQLException {
                T result = work.apply(connection);
                throw new ConnectionCloseException("Failed to close connection", closeError);
            }
        };
        JdbcTemplate closeFailingJdbc = new JdbcTemplate(closeFailingProvider, sqliteTranslator);

        assertThatThrownBy(() -> closeFailingJdbc.queryForList("SELECT id FROM t", ps -> {
        }, rs -> rs.getString("id")))
            .isInstanceOf(PersistenceAccessException.class)
            .hasMessageContaining("Failed to close connection after SQL query")
            .hasCauseInstanceOf(ConnectionCloseException.class)
            .getCause()
            .hasCause(closeError);
    }

    @Test
    void update_rejects_null_sql_but_still_closes_connection() throws SQLException {
        assertThatThrownBy(() -> jdbc.update(null, ps -> {
        }))
            .isInstanceOf(NullPointerException.class)
            .hasMessageContaining("sql");

        verify(connection).close();
    }

    @Test
    void update_rejects_null_binder_but_still_closes_connection() throws SQLException {
        assertThatThrownBy(() -> jdbc.update("UPDATE t SET v = 1", null))
            .isInstanceOf(NullPointerException.class)
            .hasMessageContaining("binder");

        verify(connection).close();
    }

    @Test
    void queryForList_rejects_null_mapper_without_touching_connection() {
        assertThatThrownBy(() -> jdbc.queryForList("SELECT 1", ps -> {
        }, null))
            .isInstanceOf(NullPointerException.class)
            .hasMessageContaining("mapper");

        verifyNoInteractions(connection);
    }

    @Test
    void queryForList_rejects_null_sql_but_still_closes_connection() throws SQLException {
        assertThatThrownBy(() -> jdbc.queryForList(null, ps -> {
        }, rs -> rs.getString("id")))
            .isInstanceOf(NullPointerException.class)
            .hasMessageContaining("sql");

        verify(connection).close();
    }

    @Test
    void queryForList_rejects_null_binder_but_still_closes_connection() throws SQLException {
        assertThatThrownBy(() -> jdbc.queryForList("SELECT 1", null, rs -> rs.getString("id")))
            .isInstanceOf(NullPointerException.class)
            .hasMessageContaining("binder");

        verify(connection).close();
    }

    @Test
    void queryForList_two_arg_overload_runs_with_no_parameters() throws Exception {
        when(connection.prepareStatement("SELECT id FROM t")).thenReturn(statement);
        when(statement.executeQuery()).thenReturn(resultSet);
        when(resultSet.next()).thenReturn(true, false);
        when(resultSet.getString("id")).thenReturn("a");

        List<String> result = jdbc.queryForList("SELECT id FROM t", rs -> rs.getString("id"));

        assertThat(result).containsExactly("a");
    }

    @Test
    void queryForList_maps_each_row_in_order() throws Exception {
        stubQuery();
        when(resultSet.next()).thenReturn(true, true, true, false);
        when(resultSet.getString("id")).thenReturn("a", "b", "c");

        List<String> result = jdbc.queryForList("SELECT id FROM t", ps -> {
        }, rs -> rs.getString("id"));

        assertThat(result).containsExactly("a", "b", "c");
    }

    @Test
    void queryForOptional_returns_mapped_value_when_row_present() throws Exception {
        stubQuery();
        when(resultSet.next()).thenReturn(true);
        when(resultSet.getString("id")).thenReturn("a");

        Optional<String> result = jdbc.queryForOptional("SELECT id FROM t", ps -> {
        }, rs -> rs.getString("id"));

        assertThat(result).contains("a");
    }

    @Test
    void queryForOptional_returns_empty_when_mapper_returns_null_for_present_row() throws Exception {
        stubQuery();
        when(resultSet.next()).thenReturn(true);

        Optional<String> result = jdbc.queryForOptional("SELECT id FROM t", ps -> {
        }, rs -> null);

        assertThat(result).isEmpty();
    }

    @Test
    void query_wraps_resultSet_close_failure_when_try_body_succeeds() throws Exception {
        stubQuery();
        SQLException closeFailure = new SQLException("result set close failed");
        doThrow(closeFailure).when(resultSet).close();

        assertThatThrownBy(() -> jdbc.queryForList("SELECT id FROM t", ps -> {
        }, rs -> rs.getString("id")))
            .isInstanceOf(PersistenceAccessException.class)
            .hasMessageContaining("SQL query failed")
            .hasCause(closeFailure);

        verify(statement).close();
        verify(connection).close();
    }

    @Test
    void query_preserves_suppressed_exception_when_mapper_and_resultSet_close_both_fail() throws Exception {
        when(connection.prepareStatement("SELECT id FROM t")).thenReturn(statement);
        when(statement.executeQuery()).thenReturn(resultSet);
        SQLException mapperFailure = new SQLException("mapper failed");
        SQLException closeFailure = new SQLException("result set close failed");
        doThrow(closeFailure).when(resultSet).close();

        assertThatThrownBy(() -> jdbc.query("SELECT id FROM t", ps -> {
        }, rs -> {
            throw mapperFailure;
        }))
            .isInstanceOf(PersistenceAccessException.class)
            .hasCause(mapperFailure);

        assertThat(mapperFailure.getSuppressed()).contains(closeFailure);
    }

    @Test
    void query_rejects_null_extractor() {
        assertThatThrownBy(() -> jdbc.query("SELECT 1", ps -> {
        }, null))
            .isInstanceOf(NullPointerException.class)
            .hasMessageContaining("extractor");
    }

    @Test
    void batchUpdate_with_empty_binders_returns_empty_array_without_touching_connection() {
        int[] affected = jdbc.batchUpdate("UPDATE t SET v = ?", List.of());

        assertThat(affected).isEmpty();
        verifyNoInteractions(connection);
    }

    @Test
    void batchUpdate_binds_each_statement_and_executes_as_one_batch() throws Exception {
        when(connection.prepareStatement("UPDATE t SET v = ?")).thenReturn(statement);
        when(statement.executeBatch()).thenReturn(new int[]{1, 1, 1});

        List<StatementBinder> binders = List.of(
            ps -> ps.setString(1, "a"),
            ps -> ps.setString(1, "b"),
            ps -> ps.setString(1, "c")
        );

        int[] affected = jdbc.batchUpdate("UPDATE t SET v = ?", binders);

        assertThat(affected).containsExactly(1, 1, 1);
        verify(statement).setString(1, "a");
        verify(statement).setString(1, "b");
        verify(statement).setString(1, "c");
        verify(statement, times(3)).addBatch();
        verify(statement).executeBatch();
        verify(statement).close();
        verify(connection).close();
    }

    @Test
    void batchUpdate_rejects_null_binders() {
        assertThatThrownBy(() -> jdbc.batchUpdate("UPDATE t SET v = ?", null))
            .isInstanceOf(NullPointerException.class)
            .hasMessageContaining("binders");
    }

    @Test
    void batchUpdate_connection_acquisition_failure_becomes_persistence_access_exception() {
        SQLException cause = new SQLException("cannot connect");
        ConnectionProvider failingProvider = new ConnectionProvider() {
            @Override
            public <T> T withConnection(Function<Connection, T> work) throws SQLException {
                throw cause;
            }
        };
        JdbcTemplate failingJdbc = new JdbcTemplate(failingProvider, sqliteTranslator);

        assertThatThrownBy(() -> failingJdbc.batchUpdate("UPDATE t SET v = ?", List.of(ps -> ps.setString(1, "a"))))
            .isInstanceOf(PersistenceAccessException.class)
            .hasMessageContaining("Failed to acquire connection for SQL batch update")
            .hasCause(cause);
    }

    @Test
    void batchUpdate_connection_closing_failure_becomes_persistence_access_exception() throws Exception {
        when(connection.prepareStatement(anyString())).thenReturn(statement);
        when(statement.executeBatch()).thenReturn(new int[]{1});
        SQLException closeError = new SQLException("close failed");
        ConnectionProvider closeFailingProvider = new ConnectionProvider() {
            @Override
            public <T> T withConnection(Function<Connection, T> work) throws SQLException {
                T result = work.apply(connection);
                throw new ConnectionCloseException("Failed to close connection", closeError);
            }
        };
        JdbcTemplate closeFailingJdbc = new JdbcTemplate(closeFailingProvider, sqliteTranslator);

        assertThatThrownBy(() -> closeFailingJdbc.batchUpdate("UPDATE t SET v = ?", List.of(ps -> ps.setString(1, "a"))))
            .isInstanceOf(PersistenceAccessException.class)
            .hasMessageContaining("Failed to close connection after SQL batch update")
            .hasCauseInstanceOf(ConnectionCloseException.class)
            .getCause()
            .hasCause(closeError);
    }

    @Test
    void batchUpdate_binding_sql_failure_closes_statement_and_wraps_as_batch_failure() throws Exception {
        when(connection.prepareStatement(anyString())).thenReturn(statement);
        SQLException bindFailure = new SQLException("bad parameter");
        doThrow(bindFailure).when(statement).setString(1, "bad");

        assertThatThrownBy(() -> jdbc.batchUpdate("UPDATE t SET v = ?", List.of(ps -> ps.setString(1, "bad"))))
            .isInstanceOf(PersistenceAccessException.class)
            .hasMessageContaining("SQL batch update failed")
            .hasCause(bindFailure);

        verify(statement).close();
        verify(connection).close();
    }

    @Test
    void batchUpdate_runtime_binding_failure_is_not_wrapped_and_statement_is_closed() throws Exception {
        when(connection.prepareStatement(anyString())).thenReturn(statement);

        List<StatementBinder> binders = List.of(ps -> {
            throw new IllegalStateException("binder bug");
        });

        assertThatThrownBy(() -> jdbc.batchUpdate("UPDATE t SET v = ?", binders))
            .isInstanceOf(IllegalStateException.class)
            .hasMessage("binder bug");

        verify(statement).close();
        verify(connection).close();
    }

    @Test
    void batchUpdate_addBatch_failure_closes_statement_and_wraps_as_batch_failure() throws Exception {
        when(connection.prepareStatement(anyString())).thenReturn(statement);
        SQLException addBatchFailure = new SQLException("addBatch failed");
        doThrow(addBatchFailure).when(statement).addBatch();

        assertThatThrownBy(() -> jdbc.batchUpdate("UPDATE t SET v = ?", List.of(ps -> ps.setString(1, "a"))))
            .isInstanceOf(PersistenceAccessException.class)
            .hasMessageContaining("SQL batch update failed")
            .hasCause(addBatchFailure);

        verify(statement).close();
        verify(connection).close();
    }

    @Test
    void batchUpdate_executeBatch_failure_closes_statement_and_wraps_as_batch_failure() throws Exception {
        when(connection.prepareStatement(anyString())).thenReturn(statement);
        SQLException execFailure = new SQLException("executeBatch failed");
        when(statement.executeBatch()).thenThrow(execFailure);

        assertThatThrownBy(() -> jdbc.batchUpdate("UPDATE t SET v = ?", List.of(ps -> ps.setString(1, "a"))))
            .isInstanceOf(PersistenceAccessException.class)
            .hasMessageContaining("SQL batch update failed")
            .hasCause(execFailure);

        verify(statement).close();
        verify(connection).close();
    }

    @Test
    void batchUpdate_suppressed_exceptions_preserved_when_statement_close_fails() throws Exception {
        when(connection.prepareStatement(anyString())).thenReturn(statement);
        SQLException execFailure = new SQLException("executeBatch failed");
        when(statement.executeBatch()).thenThrow(execFailure);
        SQLException closeFailure = new SQLException("close failure");
        doThrow(closeFailure).when(statement).close();

        assertThatThrownBy(() -> jdbc.batchUpdate("UPDATE t SET v = ?", List.of(ps -> ps.setString(1, "a"))))
            .isInstanceOf(PersistenceAccessException.class)
            .hasCause(execFailure);

        assertThat(execFailure.getSuppressed()).contains(closeFailure);
    }

    @Test
    void batchUpdate_sqlite_constraint_violation_is_translated_correctly() throws Exception {
        when(connection.prepareStatement(anyString())).thenReturn(statement);
        SQLiteException sqliteException = new SQLiteException("constraint failed", SQLiteErrorCode.SQLITE_CONSTRAINT_UNIQUE);
        when(statement.executeBatch()).thenThrow(sqliteException);

        assertThatThrownBy(() -> jdbc.batchUpdate("INSERT INTO t VALUES (?)", List.of(ps -> ps.setInt(1, 1))))
            .isInstanceOf(PersistenceConstraintViolationException.class)
            .satisfies(e -> {
                PersistenceConstraintViolationException ex = (PersistenceConstraintViolationException) e;
                assertThat(ex.getType()).isEqualTo(Type.UNIQUE);
                assertThat(ex.getCause()).isSameAs(sqliteException);
            });
    }

    private void assertConstraintTranslation(SQLiteErrorCode errorCode, Type expectedType) throws Exception {
        when(connection.prepareStatement(anyString())).thenReturn(statement);
        SQLiteException sqliteException = new SQLiteException("constraint failed", errorCode);
        doThrow(sqliteException).when(statement).executeUpdate();

        assertThatThrownBy(() -> jdbc.update("INSERT INTO t VALUES (1)", ps -> {
        }))
            .isInstanceOf(PersistenceConstraintViolationException.class)
            .satisfies(e -> {
                PersistenceConstraintViolationException ex = (PersistenceConstraintViolationException) e;
                assertThat(ex.getType()).isEqualTo(expectedType);
                assertThat(ex.getCause()).isSameAs(sqliteException);
            });
    }

    private void stubQuery() throws SQLException {
        when(connection.prepareStatement("SELECT id FROM t")).thenReturn(statement);
        when(statement.executeQuery()).thenReturn(resultSet);
        when(resultSet.next()).thenReturn(false);
    }
}

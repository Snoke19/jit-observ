package com.observe.shared.persistence.sqlite;

import com.observe.shared.persistence.PersistenceAccessException;
import com.observe.shared.persistence.PersistenceConstraintViolationException;
import com.observe.shared.persistence.PersistenceConstraintViolationException.Type;
import com.observe.shared.persistence.PersistenceException;
import org.junit.jupiter.api.Test;
import org.sqlite.SQLiteErrorCode;
import org.sqlite.SQLiteException;

import java.sql.SQLException;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class SqliteExceptionTranslatorTest {

    private final SqliteExceptionTranslator translator = new SqliteExceptionTranslator();

    @Test
    void translates_unique_constraint() {
        SQLiteException ex = new SQLiteException("UNIQUE constraint failed: t.a", SQLiteErrorCode.SQLITE_CONSTRAINT_UNIQUE);
        PersistenceException translated = translator.translate("Failed", ex);

        assertThat(translated).isInstanceOf(PersistenceConstraintViolationException.class);
        PersistenceConstraintViolationException violation = (PersistenceConstraintViolationException) translated;
        assertThat(violation.getType()).isEqualTo(Type.UNIQUE);
        assertThat(violation.getCause()).isSameAs(ex);
    }

    @Test
    void translates_foreign_key_constraint() {
        SQLiteException ex = new SQLiteException("FOREIGN KEY constraint failed", SQLiteErrorCode.SQLITE_CONSTRAINT_FOREIGNKEY);
        PersistenceException translated = translator.translate("Failed", ex);

        assertThat(translated).isInstanceOf(PersistenceConstraintViolationException.class);
        PersistenceConstraintViolationException violation = (PersistenceConstraintViolationException) translated;
        assertThat(violation.getType()).isEqualTo(Type.FOREIGN_KEY);
        assertThat(violation.getCause()).isSameAs(ex);
    }

    @Test
    void translates_not_null_constraint() {
        SQLiteException ex = new SQLiteException("NOT NULL constraint failed", SQLiteErrorCode.SQLITE_CONSTRAINT_NOTNULL);
        PersistenceException translated = translator.translate("Failed", ex);

        assertThat(translated).isInstanceOf(PersistenceConstraintViolationException.class);
        PersistenceConstraintViolationException violation = (PersistenceConstraintViolationException) translated;
        assertThat(violation.getType()).isEqualTo(Type.NOT_NULL);
        assertThat(violation.getCause()).isSameAs(ex);
    }

    @Test
    void translates_check_constraint() {
        SQLiteException ex = new SQLiteException("CHECK constraint failed", SQLiteErrorCode.SQLITE_CONSTRAINT_CHECK);
        PersistenceException translated = translator.translate("Failed", ex);

        assertThat(translated).isInstanceOf(PersistenceConstraintViolationException.class);
        PersistenceConstraintViolationException violation = (PersistenceConstraintViolationException) translated;
        assertThat(violation.getType()).isEqualTo(Type.CHECK);
        assertThat(violation.getCause()).isSameAs(ex);
    }

    @Test
    void translates_unknown_constraint() {
        SQLiteException ex = new SQLiteException("constraint failed", SQLiteErrorCode.SQLITE_CONSTRAINT);
        PersistenceException translated = translator.translate("Failed", ex);

        assertThat(translated).isInstanceOf(PersistenceConstraintViolationException.class);
        PersistenceConstraintViolationException violation = (PersistenceConstraintViolationException) translated;
        assertThat(violation.getType()).isEqualTo(Type.UNKNOWN);
        assertThat(violation.getCause()).isSameAs(ex);
    }

    @Test
    void translates_extended_constraint_codes_to_unknown() {
        for (SQLiteErrorCode code : List.of(
            SQLiteErrorCode.SQLITE_CONSTRAINT,
            SQLiteErrorCode.SQLITE_CONSTRAINT_TRIGGER,
            SQLiteErrorCode.SQLITE_CONSTRAINT_ROWID,
            SQLiteErrorCode.SQLITE_CONSTRAINT_COMMITHOOK)) {
            SQLiteException ex = new SQLiteException("constraint failed", code);
            PersistenceException translated = translator.translate("Failed", ex);

            assertThat(translated).isInstanceOf(PersistenceConstraintViolationException.class);
            assertThat(((PersistenceConstraintViolationException) translated).getType()).isEqualTo(Type.UNKNOWN);
        }
    }

    @Test
    void classification_uses_error_code_not_exception_message() {
        SQLiteException ex = new SQLiteException("FOREIGN KEY constraint failed", SQLiteErrorCode.SQLITE_CONSTRAINT_UNIQUE);
        PersistenceException translated = translator.translate("Failed", ex);

        PersistenceConstraintViolationException violation = (PersistenceConstraintViolationException) translated;
        assertThat(violation.getType()).isEqualTo(Type.UNIQUE);
    }

    @Test
    void non_constraint_code_with_constraint_message_is_access_failure() {
        SQLiteException ex = new SQLiteException("UNIQUE constraint failed: t.a", SQLiteErrorCode.SQLITE_BUSY);
        PersistenceException translated = translator.translate("Failed", ex);

        assertThat(translated).isInstanceOf(PersistenceAccessException.class);
        assertThat(translated.getCause()).isSameAs(ex);
    }

    @Test
    void plain_sql_exception_with_constraint_message_is_access_failure() {
        SQLException ex = new SQLException("UNIQUE constraint failed: t.a");
        PersistenceException translated = translator.translate("Failed", ex);

        assertThat(translated).isInstanceOf(PersistenceAccessException.class);
        assertThat(translated.getCause()).isSameAs(ex);
    }

    @Test
    void translates_non_constraint_sqlite_failure_to_access_exception() {
        SQLiteException ex = new SQLiteException("database locked", SQLiteErrorCode.SQLITE_BUSY);
        PersistenceException translated = translator.translate("Failed", ex);

        assertThat(translated).isInstanceOf(PersistenceAccessException.class);
        assertThat(translated.getCause()).isSameAs(ex);
    }

    @Test
    void translates_standard_sql_exception_to_access_exception() {
        SQLException ex = new SQLException("connection dead");
        PersistenceException translated = translator.translate("Failed", ex);

        assertThat(translated).isInstanceOf(PersistenceAccessException.class);
        assertThat(translated.getCause()).isSameAs(ex);
    }
}

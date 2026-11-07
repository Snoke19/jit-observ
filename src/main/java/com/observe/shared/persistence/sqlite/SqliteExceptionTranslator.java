package com.observe.shared.persistence.sqlite;

import com.observe.shared.persistence.PersistenceAccessException;
import com.observe.shared.persistence.PersistenceConstraintViolationException;
import com.observe.shared.persistence.PersistenceConstraintViolationException.Type;
import com.observe.shared.persistence.PersistenceException;
import com.observe.shared.persistence.PersistenceExceptionTranslator;
import org.sqlite.SQLiteErrorCode;
import org.sqlite.SQLiteException;

import java.sql.SQLException;

public final class SqliteExceptionTranslator implements PersistenceExceptionTranslator {

    @Override
    public PersistenceException translate(String message, SQLException exception) {
        Type constraintType = classifyConstraint(exception);
        if (constraintType != null) {
            return new PersistenceConstraintViolationException(message, constraintType, exception);
        }
        return new PersistenceAccessException(message, exception);
    }

    private Type classifyConstraint(Throwable failure) {
        for (Throwable current = failure; current != null; current = current.getCause()) {
            if (current instanceof SQLiteException sqlite) {
                return mapSqliteException(sqlite);
            }
        }
        return null;
    }

    private static Type mapSqliteException(SQLiteException sqlite) {
        SQLiteErrorCode code = sqlite.getResultCode();
        if (code == null) {
            try {
                code = SQLiteErrorCode.getErrorCode(sqlite.getErrorCode());
            } catch (Exception ignored) {
                // Keep code null if lookup fails
            }
        }

        if (code == null) {
            return null;
        }

        return switch (code) {
            case SQLITE_CONSTRAINT_UNIQUE, SQLITE_CONSTRAINT_PRIMARYKEY -> Type.UNIQUE;
            case SQLITE_CONSTRAINT_FOREIGNKEY -> Type.FOREIGN_KEY;
            case SQLITE_CONSTRAINT_NOTNULL -> Type.NOT_NULL;
            case SQLITE_CONSTRAINT_CHECK -> Type.CHECK;
            default -> code.name().startsWith("SQLITE_CONSTRAINT") ? Type.UNKNOWN : null;
        };
    }
}

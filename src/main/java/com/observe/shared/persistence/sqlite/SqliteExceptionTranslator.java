package com.observe.shared.persistence.sqlite;

import com.observe.shared.persistence.PersistenceAccessException;
import com.observe.shared.persistence.PersistenceConstraintViolationException;
import com.observe.shared.persistence.PersistenceConstraintViolationException.Type;
import com.observe.shared.persistence.PersistenceException;
import com.observe.shared.persistence.PersistenceExceptionTranslator;
import org.sqlite.SQLiteErrorCode;
import org.sqlite.SQLiteException;

import java.sql.SQLException;
import java.util.Locale;

public final class SqliteExceptionTranslator implements PersistenceExceptionTranslator {

    @Override
    public PersistenceException translate(String message, String sql, SQLException exception) {
        String detailMessage = message + ": " + inline(sql);
        Type constraintType = classifyConstraint(exception);
        if (constraintType != null) {
            return new PersistenceConstraintViolationException(detailMessage, constraintType, exception);
        }
        return new PersistenceAccessException(detailMessage, exception);
    }

    public Type classifyConstraint(Throwable failure) {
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

        if (code != null) {
            switch (code) {
                case SQLITE_CONSTRAINT_UNIQUE, SQLITE_CONSTRAINT_PRIMARYKEY -> {
                    return Type.UNIQUE;
                }
                case SQLITE_CONSTRAINT_FOREIGNKEY -> {
                    return Type.FOREIGN_KEY;
                }
                case SQLITE_CONSTRAINT_NOTNULL -> {
                    return Type.NOT_NULL;
                }
                case SQLITE_CONSTRAINT_CHECK -> {
                    return Type.CHECK;
                }
                case SQLITE_CONSTRAINT,
                     SQLITE_CONSTRAINT_COMMITHOOK,
                     SQLITE_CONSTRAINT_DATATYPE,
                     SQLITE_CONSTRAINT_FUNCTION,
                     SQLITE_CONSTRAINT_PINNED,
                     SQLITE_CONSTRAINT_ROWID,
                     SQLITE_CONSTRAINT_TRIGGER,
                     SQLITE_CONSTRAINT_VTAB -> {
                    return fallbackFromMessage(sqlite.getMessage());
                }
                default -> {
                    if (code.name().startsWith("SQLITE_CONSTRAINT")) {
                        return fallbackFromMessage(sqlite.getMessage());
                    }
                    return null;
                }
            }
        }

        String msg = sqlite.getMessage();
        if (msg != null && msg.toUpperCase(Locale.ROOT).contains("CONSTRAINT")) {
            return fallbackFromMessage(msg);
        }

        return null;
    }

    private static Type fallbackFromMessage(String message) {
        if (message != null) {
            String upper = message.toUpperCase(Locale.ROOT);
            if (upper.contains("UNIQUE") || upper.contains("PRIMARY KEY")) {
                return Type.UNIQUE;
            }
            if (upper.contains("FOREIGN KEY")) {
                return Type.FOREIGN_KEY;
            }
            if (upper.contains("NOT NULL")) {
                return Type.NOT_NULL;
            }
            if (upper.contains("CHECK")) {
                return Type.CHECK;
            }
        }
        return Type.UNKNOWN;
    }

    private static String inline(String sql) {
        return sql == null ? "" : sql.replaceAll("\\s+", " ").strip();
    }
}

package com.observe.shared.persistence;

import java.sql.SQLException;

/**
 * Translates a JDBC failure into a persistence exception. The message is
 * already fully formatted (including any SQL text) by the caller.
 */
@FunctionalInterface
public interface PersistenceExceptionTranslator {

    PersistenceException translate(String message, SQLException exception);
}

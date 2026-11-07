package com.observe.shared.persistence;

import java.sql.SQLException;

@FunctionalInterface
public interface PersistenceExceptionTranslator {

    PersistenceException translate(String message, String sql, SQLException exception);
}

package com.observe.shared.persistence.jdbc;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.function.Function;

public interface ConnectionProvider {

    /**
     * Runs work with a borrowed connection. The provider owns the connection's
     * lifecycle; callers must not close it. SQLExceptions report connection
     * acquisition or release failures, not failures from the callback.
     */
    <T> T withConnection(Function<Connection, T> work) throws SQLException;
}

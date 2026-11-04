package com.observe.shared.persistence.jdbc;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.function.Function;

public interface ConnectionProvider {

    <T> T withConnection(Function<Connection, T> work) throws SQLException;
}

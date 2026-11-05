package com.observe.shared.persistence.jdbc;

import java.sql.SQLException;

public final class ConnectionCloseException extends SQLException {

    public ConnectionCloseException(String message, SQLException cause) {
        super(message, cause);
    }
}

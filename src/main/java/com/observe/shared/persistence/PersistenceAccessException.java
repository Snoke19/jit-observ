package com.observe.shared.persistence;

public class PersistenceAccessException extends PersistenceException {

    public PersistenceAccessException(String message) {
        super(message);
    }

    public PersistenceAccessException(String message, Throwable cause) {
        super(message, cause);
    }
}

package com.observe.shared.persistence;

public class PersistenceUnexpectedResultException extends PersistenceException {

    public PersistenceUnexpectedResultException(String message) {
        super(message);
    }

    public PersistenceUnexpectedResultException(String message, Throwable cause) {
        super(message, cause);
    }
}

package com.observe.shared.persistence;

import java.util.Objects;

public class PersistenceConstraintViolationException extends PersistenceException {

    public enum Type {
        UNIQUE,
        FOREIGN_KEY,
        NOT_NULL,
        CHECK,
        UNKNOWN
    }

    private final Type type;

    public PersistenceConstraintViolationException(String message, Type type, Throwable cause) {
        super(message, cause);
        this.type = Objects.requireNonNull(type, "type");
    }

    public PersistenceConstraintViolationException(String message, Type type) {
        super(message);
        this.type = Objects.requireNonNull(type, "type");
    }

    public PersistenceConstraintViolationException(Type type, Throwable cause) {
        super(cause);
        this.type = Objects.requireNonNull(type, "type");
    }

    public Type getType() {
        return type;
    }
}

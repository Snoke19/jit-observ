package com.observe.exception;

import com.observe.session.model.Session;
import lombok.Getter;

@Getter
public class NotPendingException extends RuntimeException {

    private final Session.State state;

    public NotPendingException(Session.State state) {
        super("Session is not pending: " + state);
        this.state = state;
    }
}

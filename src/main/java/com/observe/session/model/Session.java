package com.observe.session.model;

import lombok.Data;
import lombok.experimental.SuperBuilder;

import java.time.Instant;

@Data
@SuperBuilder(toBuilder = true)
public class Session {

    public enum State {PENDING, RUNNING, DONE, FAILED}

    public enum Status {OK, WARN, ERROR}

    private final String id;
    private final String name;
    private final State state;
    private final Status status;
    private final Instant createdAt;

    private final String reportPath;
    private final Long reportSize;

    private final String workspaceId;

    public Session failed() {
        return toBuilder()
            .state(State.FAILED)
            .status(Status.ERROR)
            .build();
    }

    public boolean isPending() {
        return state == State.PENDING || state == State.FAILED;
    }

    public boolean isDone() {
        return state == State.DONE;
    }
}
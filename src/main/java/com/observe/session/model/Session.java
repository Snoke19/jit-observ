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
    private final Instant completedAt;
    private final Instant loadedAt;

    private final String reportPath;
    private final Long reportSize;

    private final String workspaceId;

    public static Session pending(String id, String name) {
        return builder()
            .id(id)
            .name(name)
            .createdAt(Instant.now())
            .loadedAt(Instant.now())
            .state(State.PENDING)
            .build();
    }

    public Session done(Status status, String reportPath, long reportSize) {
        return toBuilder()
            .state(State.DONE)
            .status(status)
            .completedAt(Instant.now())
            .reportPath(reportPath)
            .reportSize(reportSize)
            .build();
    }

    public Session failed() {
        return toBuilder()
            .state(State.FAILED)
            .status(Status.ERROR)
            .completedAt(Instant.now())
            .build();
    }

    public boolean isPending() {
        return state == State.PENDING || state == State.FAILED;
    }

    public boolean isDone() {
        return state == State.DONE;
    }

    public boolean hasReport() {
        return reportPath != null;
    }
}
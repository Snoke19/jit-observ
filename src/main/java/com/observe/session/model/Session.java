package com.observe.session.model;

import lombok.Builder;
import lombok.Data;

import java.time.Instant;

@Data
@Builder
public class Session {

    public enum State {PENDING, RUNNING, DONE, FAILED}

    public enum Status {OK, WARN, ERROR}

    private final String id;
    private final String name;
    private final State state;
    private final Status status;
    private final Instant createdAt;

    private final String reportPath;
    private final Long reportFileSize;

    private final String workspaceId;

    public Session failed() {
        return Session.builder()
                .id(id)
                .name(name)
                .createdAt(createdAt)
            .state(State.FAILED)
            .status(Status.ERROR)
                .workspaceId(workspaceId)
                .reportPath(reportPath)
                .reportFileSize(reportFileSize)
            .build();
    }

    public boolean isDone() {
        return state == State.DONE;
    }
}
package com.observe.domain.session.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;

import java.time.Instant;
import java.util.UUID;

@Data
@Builder
@AllArgsConstructor
public class Session {

    public enum State {PENDING, RUNNING, DONE, FAILED}

    public enum Status {OK, WARN, ERROR}

    private final UUID id;
    private final String name;
    private final State state;
    private final Status status;
    private final Instant createdAt;

    private final Long reportFileSize;

    private final String workspaceId;

    public Session failed() {
        return copy(name, State.FAILED, Status.ERROR, reportFileSize);
    }

    public Session copy(String name, State state, Status status, Long reportFileSize) {
        return Session.builder()
            .id(id)
            .name(name)
            .createdAt(createdAt)
            .state(state)
            .status(status)
            .workspaceId(workspaceId)
            .reportFileSize(reportFileSize)
            .build();
    }

    public boolean isDone() {
        return state == State.DONE;
    }
}
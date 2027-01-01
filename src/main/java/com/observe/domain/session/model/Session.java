package com.observe.domain.session.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;

import java.time.Instant;
import java.util.List;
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

    @Builder.Default
    private final List<String> classLocations = List.of();

    public Session failed() {
        return copy(name, State.FAILED, Status.ERROR, reportFileSize);
    }

    public Session copy(String name, State state, Status status, Long reportFileSize) {
        return copy(name, state, status, reportFileSize, classLocations);
    }

    public Session copy(String name, State state, Status status, Long reportFileSize, List<String> classLocations) {
        return Session.builder()
            .id(id)
            .name(name)
            .createdAt(createdAt)
            .state(state)
            .status(status)
            .workspaceId(workspaceId)
            .reportFileSize(reportFileSize)
            .classLocations(classLocations)
            .build();
    }

    public boolean isDone() {
        return state == State.DONE;
    }
}
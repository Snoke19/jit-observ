package com.observe.session;

import lombok.Data;
import lombok.experimental.SuperBuilder;

import java.nio.file.Path;
import java.time.Instant;

@Data
@SuperBuilder(toBuilder = true)
public class Session {

    public enum State {PENDING, RUNNING, DONE, FAILED}

    public enum Status {OK, WARN, ERROR}

    private final String id;
    private final String name;
    private final Path sourcePath;
    private final Instant loadedAt;
    private final State state;
    private final Status status;
    private final String warning;
    private final String error;

    private final String reportPath;
    private final Long reportSize;

    public static Session pending(String id, String name) {
        return builder()
            .id(id)
            .name(name)
            .loadedAt(Instant.now())
            .state(State.PENDING)
            .build();
    }

    public Session running() {
        return toBuilder()
            .state(State.RUNNING)
            .error(null)
            .build();
    }

    public Session failed(String error) {
        return toBuilder()
            .state(State.FAILED)
            .status(Status.ERROR)
            .warning(null)
            .error(error)
            .reportPath(null)
            .reportSize(null)
            .build();
    }

    public Session withReport(String reportPath, long reportSize) {
        return toBuilder()
            .reportPath(reportPath)
            .reportSize(reportSize)
            .build();
    }

    public boolean isDone() {
        return state == State.DONE;
    }

    public boolean hasReport() {
        return reportPath != null;
    }
}
package com.observe.workspace.session;

import com.observe.report.ReportRunner;
import lombok.Builder;
import lombok.Data;

import java.nio.file.Path;
import java.time.Instant;

@Data
@Builder(toBuilder = true)
public final class Session {

    public enum State {PENDING, RUNNING, DONE, FAILED}

    public enum Status {OK, WARN, ERROR}

    private final String id;
    private final String name;
    private final Path sourcePath;
    private final Instant loadedAt;
    private final State state;
    private final ReportRunner report;

    private final Status status;
    private final String warning;
    private final String error;

    public static Session pending(String id, String name, Path sourcePath) {
        return builder()
            .id(id).name(name).sourcePath(sourcePath)
            .loadedAt(Instant.now())
            .state(State.PENDING)
            .build();
    }

    public static Session done(String id, String name, Path sourcePath, ReportRunner report, Status status, String warning) {
        return builder()
            .id(id).name(name).sourcePath(sourcePath)
            .loadedAt(Instant.now())
            .state(State.DONE)
            .report(report)
            .status(status)
            .warning(warning)
            .build();
    }

    public Session running() {
        return toBuilder()
            .state(State.RUNNING)
            .report(null)
            .error(null)
            .build();
    }

    public Session failed(String error) {
        return toBuilder()
            .state(State.FAILED)
            .report(null)
            .status(Status.ERROR)
            .warning(null)
            .error(error)
            .build();
    }

    public Session adoptOutcome(Session completed) {
        if (completed == null || !completed.isDone()) return this;

        return toBuilder()
            .state(State.DONE)
            .report(completed.report)
            .status(completed.status)
            .warning(completed.warning)
            .error(null)
            .build();
    }

    public Session release() {
        return report == null ? this : toBuilder().report(null).build();
    }

    public boolean isDone() {
        return state == State.DONE;
    }
}
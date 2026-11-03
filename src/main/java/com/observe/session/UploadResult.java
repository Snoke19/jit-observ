package com.observe.session;

import com.observe.session.dto.SessionResponse;
import com.observe.session.model.Session;

import java.util.function.Function;

public sealed interface UploadResult {

    <T> void match(
        Function<Accepted, T> onAccepted,
        Function<WorkspaceMissing, T> onWorkspaceMissing,
        Function<SessionMissing, T> onSessionMissing,
        Function<NotPending, T> onNotPending,
        Function<InvalidLog, T> onInvalidLog,
        Function<StorageFailed, T> onStorageFailed
    );

    record Accepted(SessionResponse session) implements UploadResult {
        @Override
        public <T> void match(Function<Accepted, T> onAccepted,
                              Function<WorkspaceMissing, T> onWorkspaceMissing,
                              Function<SessionMissing, T> onSessionMissing,
                              Function<NotPending, T> onNotPending,
                              Function<InvalidLog, T> onInvalidLog,
                              Function<StorageFailed, T> onStorageFailed) {
            onAccepted.apply(this);
        }
    }

    record WorkspaceMissing(String workspaceId) implements UploadResult {
        @Override
        public <T> void match(Function<Accepted, T> onAccepted,
                              Function<WorkspaceMissing, T> onWorkspaceMissing,
                              Function<SessionMissing, T> onSessionMissing,
                              Function<NotPending, T> onNotPending,
                              Function<InvalidLog, T> onInvalidLog,
                              Function<StorageFailed, T> onStorageFailed) {
            onWorkspaceMissing.apply(this);
        }
    }

    record SessionMissing(String sessionId) implements UploadResult {
        @Override
        public <T> void match(Function<Accepted, T> onAccepted,
                              Function<WorkspaceMissing, T> onWorkspaceMissing,
                              Function<SessionMissing, T> onSessionMissing,
                              Function<NotPending, T> onNotPending,
                              Function<InvalidLog, T> onInvalidLog,
                              Function<StorageFailed, T> onStorageFailed) {
            onSessionMissing.apply(this);
        }
    }

    record NotPending(Session.State state) implements UploadResult {
        @Override
        public <T> void match(Function<Accepted, T> onAccepted,
                              Function<WorkspaceMissing, T> onWorkspaceMissing,
                              Function<SessionMissing, T> onSessionMissing,
                              Function<NotPending, T> onNotPending,
                              Function<InvalidLog, T> onInvalidLog,
                              Function<StorageFailed, T> onStorageFailed) {
            onNotPending.apply(this);
        }
    }

    record InvalidLog(String sessionId, String reason) implements UploadResult {
        @Override
        public <T> void match(Function<Accepted, T> onAccepted,
                              Function<WorkspaceMissing, T> onWorkspaceMissing,
                              Function<SessionMissing, T> onSessionMissing,
                              Function<NotPending, T> onNotPending,
                              Function<InvalidLog, T> onInvalidLog,
                              Function<StorageFailed, T> onStorageFailed) {
            onInvalidLog.apply(this);
        }
    }

    record StorageFailed(String sessionId) implements UploadResult {
        @Override
        public <T> void match(Function<Accepted, T> onAccepted,
                              Function<WorkspaceMissing, T> onWorkspaceMissing,
                              Function<SessionMissing, T> onSessionMissing,
                              Function<NotPending, T> onNotPending,
                              Function<InvalidLog, T> onInvalidLog,
                              Function<StorageFailed, T> onStorageFailed) {
            onStorageFailed.apply(this);
        }
    }
}
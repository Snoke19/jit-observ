package com.observe.session;

import java.util.function.Function;

public sealed interface UploadResult {

    <T> void match(
        Function<Accepted, T> onAccepted,
        Function<WorkspaceMissing, T> onWorkspaceMissing,
        Function<SessionMissing, T> onSessionMissing,
        Function<NotPending, T> onNotPending,
        Function<Failed, T> onFailed
    );

    record Accepted(Session session) implements UploadResult {
        @Override
        public <T> void match(Function<Accepted, T> onAccepted,
                              Function<WorkspaceMissing, T> onWorkspaceMissing,
                              Function<SessionMissing, T> onSessionMissing,
                              Function<NotPending, T> onNotPending,
                              Function<Failed, T> onFailed) {
            onAccepted.apply(this);
        }
    }

    record WorkspaceMissing(String workspaceId) implements UploadResult {
        @Override
        public <T> void match(Function<Accepted, T> onAccepted,
                              Function<WorkspaceMissing, T> onWorkspaceMissing,
                              Function<SessionMissing, T> onSessionMissing,
                              Function<NotPending, T> onNotPending,
                              Function<Failed, T> onFailed) {
            onWorkspaceMissing.apply(this);
        }
    }

    record SessionMissing(String sessionId) implements UploadResult {
        @Override
        public <T> void match(Function<Accepted, T> onAccepted,
                              Function<WorkspaceMissing, T> onWorkspaceMissing,
                              Function<SessionMissing, T> onSessionMissing,
                              Function<NotPending, T> onNotPending,
                              Function<Failed, T> onFailed) {
            onSessionMissing.apply(this);
        }
    }

    record NotPending(Session.State state) implements UploadResult {
        @Override
        public <T> void match(Function<Accepted, T> onAccepted,
                              Function<WorkspaceMissing, T> onWorkspaceMissing,
                              Function<SessionMissing, T> onSessionMissing,
                              Function<NotPending, T> onNotPending,
                              Function<Failed, T> onFailed) {
            onNotPending.apply(this);
        }
    }

    record Failed(String sessionId, String reason) implements UploadResult {
        @Override
        public <T> void match(Function<Accepted, T> onAccepted,
                              Function<WorkspaceMissing, T> onWorkspaceMissing,
                              Function<SessionMissing, T> onSessionMissing,
                              Function<NotPending, T> onNotPending,
                              Function<Failed, T> onFailed) {
            onFailed.apply(this);
        }
    }
}
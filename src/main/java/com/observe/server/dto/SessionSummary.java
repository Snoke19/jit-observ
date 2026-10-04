package com.observe.server.dto;

import com.observe.workspace.session.Session;

public final class SessionSummary {

    public final String id;
    public final String name;
    public final String path;
    public final String loadedAt;
    public final String state;
    public final String status;
    public final String warning;
    public final String error;
    public final int methodCount;
    public final int compiledMethodCount;

    public SessionSummary(Session session) {
        this.id = session.getId();
        this.name = session.getName();
        this.path = session.getSourcePath() == null ? null : session.getSourcePath().toAbsolutePath().toString();
        this.loadedAt = session.getLoadedAt().toString();
        this.state = session.getState().name();
        this.status = session.getStatus() == null ? null : session.getStatus().name();
        this.warning = session.getWarning();
        this.error = session.getError();

        if (session.isDone() && session.getReport() != null) {
            this.methodCount = session.getReport().getMethods().size();
            this.compiledMethodCount = (int) session.getReport().getMethods().stream().filter(m -> m.isCompiled).count();
        } else {
            this.methodCount = 0;
            this.compiledMethodCount = 0;
        }
    }

    public static SessionSummary of(Session session) {
        return new SessionSummary(session);
    }
}

package com.observe.controller.dto;

import com.observe.report.ReportRunner;
import com.observe.session.Session;
import com.observe.session.SessionReport;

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

        ReportRunner report = session instanceof SessionReport sessionReport ? sessionReport.getReport() : null;
        if (session.isDone() && report != null) {
            this.methodCount = report.getMethods().size();
            this.compiledMethodCount = (int) report.getMethods().stream().filter(m -> m.isCompiled).count();
        } else {
            this.methodCount = 0;
            this.compiledMethodCount = 0;
        }
    }

    public static SessionSummary of(Session session) {
        return new SessionSummary(session);
    }
}

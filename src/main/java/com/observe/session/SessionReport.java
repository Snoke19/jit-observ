package com.observe.session;

import com.observe.analysis.report.ReportRunner;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.ToString;
import lombok.experimental.SuperBuilder;

@Getter
@ToString
@SuperBuilder(toBuilder = true)
@EqualsAndHashCode(callSuper = true)
public class SessionReport extends Session {

    private final ReportRunner report;

    public static SessionReport from(Session session, ReportRunner report) {
        return SessionReport.builder()
            .id(session.getId())
            .name(session.getName())
            .sourcePath(session.getSourcePath())
            .loadedAt(session.getLoadedAt())
            .state(session.getState())
            .status(session.getStatus())
            .warning(session.getWarning())
            .error(session.getError())
            .reportPath(session.getReportPath())
            .reportSize(session.getReportSize())
            .report(report)
            .build();
    }

    public Session toSession() {
        return Session.builder()
            .id(getId())
            .name(getName())
            .sourcePath(getSourcePath())
            .loadedAt(getLoadedAt())
            .state(getState())
            .status(getStatus())
            .warning(getWarning())
            .error(getError())
            .reportPath(getReportPath())
            .reportSize(getReportSize())
            .build();
    }
}
package com.observe.session;

import com.observe.analysis.report.ReportRunner;
import com.observe.session.model.Session;

public record ParsedSession(Session session, ReportRunner report, String warning) {
}

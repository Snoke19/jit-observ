package com.observe.analysis;

import com.observe.analysis.model.AnalysisReport;
import com.observe.session.model.Session;

public record SessionAnalysisResult(Session session, AnalysisReport report, String warning) {
}

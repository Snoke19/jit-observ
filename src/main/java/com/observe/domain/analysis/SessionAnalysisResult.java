package com.observe.domain.analysis;

import com.observe.domain.analysis.model.AnalysisReport;
import com.observe.domain.session.model.Session;

public record SessionAnalysisResult(Session.Status status, AnalysisReport report) {
}

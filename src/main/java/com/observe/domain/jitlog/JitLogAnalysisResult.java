package com.observe.domain.jitlog;

import com.observe.domain.analysis.AnalysisReport;
import com.observe.domain.session.model.Session;

public record JitLogAnalysisResult(Session.Status status, AnalysisReport report) {
}

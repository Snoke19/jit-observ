package com.observe.domain.jitlog.parser;

import com.observe.domain.compiled_methods.model.CompiledMethodsInfo;
import com.observe.domain.session.model.Session;
import com.observe.exception.SessionParseException;

import java.nio.file.Path;

@FunctionalInterface
public interface JitLogAnalysis {
    Result parse(String sessionId, String logDisplayName, Path logFile, JitLogFormat format) throws SessionParseException;

    record Result(Session.Status status, AnalysisReport report, CompiledMethodsInfo compiledMethods) {
    }
}

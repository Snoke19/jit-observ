package com.observe.domain.jitlog;

import com.observe.domain.compiled_methods.model.CompiledMethodsInfo;
import com.observe.exception.SessionParseException;

import java.nio.file.Path;
import java.util.List;

@FunctionalInterface
public interface JitLogParser {
    Result parse(String sessionId, String logDisplayName, Path logFile, JitLogFormat format) throws SessionParseException;

    record Result(AnalysisReport report, CompiledMethodsInfo compiledMethods, List<String> classLocations) {
        public Result {
            classLocations = classLocations == null ? List.of() : List.copyOf(classLocations);
        }
    }
}

package com.observe.infrastructure.jitlog.extract.info;

import com.observe.domain.jitlog.analysis.ClasspathInfo;
import com.observe.domain.jitlog.analysis.ParseDiagnostics;
import com.observe.domain.jitlog.extract.info.ParserInfo;

import java.util.Objects;

/**
 * Extracts diagnostics (warnings, errors, messages) into {@link ParserInfo}.
 */
final class DiagnosticsExtractor {

    private final ClasspathInfo classpath;
    private final ParseDiagnostics diagnostics;

    DiagnosticsExtractor(ClasspathInfo classpath, ParseDiagnostics diagnostics) {
        this.classpath = Objects.requireNonNull(classpath, "classpath");
        this.diagnostics = Objects.requireNonNull(diagnostics, "diagnostics");
    }

    private static void addHiddenClassWarning(ParserInfo info) {
        if (!info.isHiddenClassWarningNeeded()) return;

        String warning = info.getHiddenClassWarning();
        if (warning == null || warning.isBlank()) {
            warning = "Hidden/dynamic class files could not be located.";
        }

        if (!info.getWarnings().contains(warning)) {
            info.getWarnings().add(warning);
        }
    }

    void extract(ParserInfo info) {
        info.getConfiguredClassLocations().addAll(classpath.classLocations());
        info.getWarnings().addAll(classpath.warnings());
        info.getParseErrors().addAll(diagnostics.parseErrors());
        info.getWarnings().addAll(diagnostics.warnings());
        info.getParserMessages().addAll(diagnostics.messages());

        addHiddenClassWarning(info);
    }
}

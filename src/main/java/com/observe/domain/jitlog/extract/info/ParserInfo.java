package com.observe.domain.jitlog.extract.info;

import com.fasterxml.jackson.annotation.JsonSetter;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.ArrayList;
import java.util.List;

/**
 * Report metadata. Field names are part of the persisted JSON contract.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ParserInfo {

    private final List<String> parseErrors = new ArrayList<>();

    private String logFile;

    /** Launcher target only. JVM arguments may contain secrets and are excluded. */
    private String mainClass;

    private String vmVersion;

    private String parserName;

    private String parserVersion;

    private String logFormat;

    private int jdkMajorVersion;

    private long baseTimestamp;

    /** Presence of the end marker, independent of parse errors. */
    private boolean parseCompleted;

    private int headerLines;

    private int classLoaderLines;

    private int compilationLines;

    private int assemblyLines;

    /** Locations recorded by the producing JVM. */
    private List<String> loggedClassLocations = new ArrayList<>();

    /** Locations available to the analysis server. */
    private List<String> configuredClassLocations = new ArrayList<>();

    private List<String> configuredSourceLocations = new ArrayList<>();

    private List<String> warnings = new ArrayList<>();

    @JsonSetter("configurationWarnings")
    private void readLegacyConfigurationWarnings(List<String> values) {
        if (values != null) warnings.addAll(values);
    }

    @JsonSetter("parserWarnings")
    private void readLegacyParserWarnings(List<String> values) {
        if (values != null) warnings.addAll(values);
    }

    private List<String> modelClasses = new ArrayList<>();

    private boolean hasParseError;

    private List<String> parserMessages = new ArrayList<>();

    private boolean hiddenClassWarningNeeded;

    private String hiddenClassWarning;

    public int getTotalClassifiedLines() {
        return headerLines + classLoaderLines + compilationLines + assemblyLines;
    }
}

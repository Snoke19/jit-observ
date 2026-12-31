package com.observe.domain.jitlog;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.ArrayList;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ParserInfo {

    private String logFile;

    private String mainClass;

    private String vmVersion;
    private String vmVersionInfo;

    private String parserName;

    private String parserVersion;

    private String logFormat;

    private long baseTimestamp;

    private boolean parseCompleted;

    private int headerLines;

    private int classLoaderLines;

    private int compilationLines;

    private int assemblyLines;

    private int modelClassesCount;

    private int loggedClassLocationsCount;

    private final List<String> parseErrors = new ArrayList<>();

    @Builder.Default
    private List<String> warnings = new ArrayList<>();

    @Builder.Default
    private List<String> parserMessages = new ArrayList<>();

    public int getTotalClassifiedLines() {
        return headerLines + classLoaderLines + compilationLines + assemblyLines;
    }
}

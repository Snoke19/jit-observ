package com.observe.analysis.model;

import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serial;
import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;

@Data
@NoArgsConstructor
public class ParserInfo implements Serializable {
    @Serial
    private static final long serialVersionUID = 1L;

    public String logFile;
    public String vmCommand;

    /**
     * Class locations JITWatch resolved while loading bytecode.
     * IReadOnlyJITDataModel in 1.7.0 exposes no located-class accessor (checked
     * getLocatedClasses / getClassLocations / PackageManager - none exist), so this
     * stays empty unless such an accessor appears in a later version.
     */
    public final List<String> locatedClasses = new ArrayList<>();

    /**
     * Parse errors recorded inside the model itself.
     * The 1.7.0 model exposes no such list; parser-level errors are reported
     * through ParserInfo.parseErrors instead.
     */
    public final List<String> modelParseErrors = new ArrayList<>();

    public boolean hasParseError;
    public boolean hiddenClassWarningNeeded;
    public String hiddenClassWarning;
    public boolean assemblyAvailable;
    public String disassemblerFilename;
    public String disassemblerLibraryPath;
    public List<String> classLocations = new ArrayList<>();
    public final List<String> parseErrors = new ArrayList<>();
    public final List<String> logMessages = new ArrayList<>();
    public int headerLines;
    public int classLoaderLines;
    public int compilationLines;
    public int assemblyLines;
    public final List<HeaderLine> header = new ArrayList<>();
}

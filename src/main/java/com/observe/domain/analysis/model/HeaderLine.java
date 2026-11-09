package com.observe.domain.analysis.model;

import java.io.Serial;
import java.io.Serializable;

/**
 * One line of a log header, together with its position in the file.
 *
 * <p>Current reports no longer carry raw header lines (the header contains the
 * producer's JVM arguments, system properties and filesystem paths), so nothing
 * writes this type anymore. It is kept as a serializable class solely so
 * {@code report.ser} files written by earlier application versions can still be
 * deserialized: their streams reference this class, and the
 * {@code JavaReportSerializer} input filter must keep allowing it.</p>
 *
 * @param lineNumber 0-based line number within the log file (JITWatch numbers lines from 0,
 *                   see {@code AbstractLogParser.parseLineNumber}).
 * @param line       Raw text of the line, without the trailing newline.
 */
public record HeaderLine(long lineNumber, String line) implements Serializable {

    /**
     * Standard serialization version id.
     */
    @Serial
    private static final long serialVersionUID = 1L;

    /**
     * @param lineNumber 0-based line number within the log file
     * @param line       raw text of the line, without the trailing newline
     */
    public HeaderLine {
    }
}

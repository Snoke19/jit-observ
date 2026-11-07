package com.observe.domain.analysis.model;

import java.io.Serial;
import java.io.Serializable;

/**
 * One line of the log header, together with its position in the file.
 * Produced by {@code ParserInfoExtractor} from JITWatch's {@code NumberedLine}
 * entries in {@code SplitLog.getHeaderLines()}.
 *
 * <p>Immutable value object: fields are private final and read through the
 * Lombok-generated {@link #lineNumber ()} / {@link #line ()} accessors;
 * {@code equals}/{@code hashCode}/{@code toString} are generated as well.</p>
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

package com.observe.analysis.report;

import com.observe.analysis.model.ParserInfo;

import java.io.Serial;
import java.io.Serializable;

/**
 * The assembled JIT report. Currently carries only the {@link ParserInfo} piece;
 * further pieces (stats, compilations, code cache, tag census) will be added as
 * record components as they land.
 *
 * <p>Access pieces via the record accessors, e.g. {@code report.parserInfo()}.</p>
 */
public record ReportRunner(ParserInfo parserInfo) implements Serializable {

    /**
     * Standard serialization version id.
     */
    @Serial
    private static final long serialVersionUID = 1L;
}

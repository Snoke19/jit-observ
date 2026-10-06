package com.observe.analysis.model.tags;

import com.observe.analysis.model.Record;

import java.io.Serial;
import java.io.Serializable;

import static com.observe.analysis.parser.Attrs.shortName;

public class InlineInfo extends Record implements Serializable {
    @Serial
    private static final long serialVersionUID = 1L;
    public String caller;
    public String callee;
    /**
     * Raw callee id taken from {@code <call method='..'>}, kept for cross-checking.
     */
    public String calleeId;
    public boolean success;
    public String reason;
    /**
     * bci, or null when unknown.
     */
    public Integer bci;
    public long stamp;
    /**
     * Index into the owning {@code CompilationInfo.inlines} list of the inline
     * decision this one is nested under, or null for a top-level decision.
     * null means "unknown", not "top level" - see JitReportBuilder for how this
     * is derived and why it can be unavailable.
     */
    public Integer parentInlineIndex;

    @Override
    public String toString() {
        return String.format("    %s %s -> %s  [%s]",
            success ? "[ok]  " : "[FAIL]", shortName(caller), shortName(callee), reason);
    }
}

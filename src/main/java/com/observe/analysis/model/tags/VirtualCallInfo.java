package com.observe.analysis.model.tags;

import com.observe.analysis.model.Record;

import java.io.Serial;
import java.io.Serializable;

import static com.observe.analysis.parser.Attrs.shortName;

public class VirtualCallInfo extends Record implements Serializable {
    @Serial
    private static final long serialVersionUID = 1L;
    public String caller;
    public String callee;
    public String receiver1;
    public int receiver1Count;
    public String receiver2;
    public int receiver2Count;
    public int totalReceivers;
    public Integer bci;
    public long callCount;
    public double profFactor;

    @Override
    public String toString() {
        return String.format("    VCALL %s -> %s  %s=%d %s=%d  total=%d",
            shortName(caller), shortName(callee),
            receiver1, receiver1Count,
            receiver2 != null ? receiver2 : "-",
            receiver2Count, totalReceivers);
    }
}

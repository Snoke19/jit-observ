package com.observe.analysis.model.tags;

import com.observe.analysis.model.Record;

import java.io.Serial;
import java.io.Serializable;

import static com.observe.analysis.parser.Attrs.shortName;

public class CallInfo extends Record implements Serializable {
    @Serial
    private static final long serialVersionUID = 1L;
    public String caller;
    public String callee;
    public String methodId;
    public boolean virtualCall;
    public boolean inlineAttempted;
    public boolean recursive;
    public long count;
    public double profFactor;
    public String receiver;
    public int receiverCount;
    public String receiver2;
    public int receiver2Count;
    public Integer bci;

    @Override
    public String toString() {
        return String.format("    CALL %s -> %s  count=%d%s",
            shortName(caller), shortName(callee), count,
            virtualCall ? "  virtual" : "");
    }
}

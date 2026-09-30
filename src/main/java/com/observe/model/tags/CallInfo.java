package com.observe.model.tags;

import com.observe.model.Record;

import static com.observe.util.Attrs.shortName;

public class CallInfo extends Record {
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

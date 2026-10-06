package com.observe.analysis.model.tags;

import com.observe.analysis.model.RawTag;
import com.observe.analysis.model.Record;

import java.io.Serial;
import java.io.Serializable;

import static com.observe.analysis.parser.Attrs.shortName;

public class JVMStartInfo extends Record implements Serializable {
    @Serial
    private static final long serialVersionUID = 1L;
    public String methodId;
    public String method;
    public Integer bci;
    public int bytes;
    public long count;
    public long backedgeCount;
    public long iicount;
    public RawTag nestedTask;

    @Override
    public String toString() {
        return String.format("    JVMS %s @%s", shortName(method), bci);
    }
}

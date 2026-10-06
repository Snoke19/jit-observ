package com.observe.analysis.model.tags;

import com.observe.analysis.model.Record;

import java.io.Serial;
import java.io.Serializable;

public class StartCompileThreadInfo extends Record implements Serializable {
    @Serial
    private static final long serialVersionUID = 1L;
    public String name;
    public String thread;
    public String process;
    public long stamp = -1;

    @Override
    public String toString() {
        return String.format("    START_COMPILE_THREAD %s (os=%s pid=%s) stamp=%d",
            name, thread, process, stamp);
    }
}

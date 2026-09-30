package com.observe.model.tags;

import com.observe.model.Record;

public class StartCompileThreadInfo extends Record {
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

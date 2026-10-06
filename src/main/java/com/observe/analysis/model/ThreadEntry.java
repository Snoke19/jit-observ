package com.observe.analysis.model;

import java.io.Serial;
import java.io.Serializable;

import java.util.ArrayList;
import java.util.List;

public class ThreadEntry implements Serializable {
    @Serial
    private static final long serialVersionUID = 1L;
    public String threadId;
    public String threadName;
    public int compilationCount;
    public int largestNativeSize;
    public int largestBytecodeSize;
    public long earliestQueuedTime;
    public long latestNMethodEmittedTime;
    public final List<String> compileIds = new ArrayList<>();
}

package com.observe.analysis.model;

import java.io.Serial;
import java.io.Serializable;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class ModelInfo implements Serializable {
    @Serial
    private static final long serialVersionUID = 1L;
    public int jdkMajorVersion;
    public long baseTimestamp;
    public long nativeBytesTotal;
    public String vmName;
    public String vmRelease;
    public String vmInfo;
    public String vmCommandLine;
    public String vmCommandTag;
    public String launcher;
    public String tty;
    public RawTag rootTag;
    public final Map<String, Long> jitStats = new LinkedHashMap<>();
    public int eventCount;
    public final Map<String, Integer> eventHistogram = new LinkedHashMap<>();
    public final List<EventEntry> events = new ArrayList<>();
    public int codeCacheEventCount;
    public final List<CodeCacheEntry> codeCacheEvents = new ArrayList<>();
    public final List<ThreadEntry> compilerThreads = new ArrayList<>();
    public int unhandledTagCount;
}

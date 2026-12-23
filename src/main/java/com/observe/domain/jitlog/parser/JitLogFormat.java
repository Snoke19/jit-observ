package com.observe.domain.jitlog.parser;

import java.util.Arrays;
import java.util.stream.Collectors;

public enum JitLogFormat {

    HOTSPOT("hotspot", "HotSpot LogCompilation"),
    J9("j9", "IBM J9 verbose GC / JIT log"),
    GRAAL("graal", "GraalVM compiler log");

    private final String key;
    private final String displayName;

    JitLogFormat(String key, String displayName) {
        this.key = key;
        this.displayName = displayName;
    }

    public String displayName() {
        return displayName;
    }

    public static JitLogFormat fromKey(String key) {
        if (key == null) return null;

        for (JitLogFormat f : values()) {
            if (f.key.equalsIgnoreCase(key)) return f;
        }

        return null;
    }

    public static JitLogFormat parse(String raw) {
        JitLogFormat format = fromKey(raw);

        if (format == null && raw != null && !raw.isBlank()) {
            throw new IllegalArgumentException("Unknown log format: '" + raw + "'. Known formats: " + keys());
        }

        return format;
    }

    public static String keys() {
        return Arrays.stream(values())
            .map(f -> f.key)
            .collect(Collectors.joining(", "));
    }
}

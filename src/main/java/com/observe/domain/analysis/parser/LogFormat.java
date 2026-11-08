package com.observe.domain.analysis.parser;

public enum LogFormat {

    HOTSPOT("hotspot", "HotSpot LogCompilation"),
    J9("j9", "IBM J9 verbose GC / JIT log"),
    GRAAL("graal", "GraalVM compiler log");

    private final String key;
    private final String displayName;

    LogFormat(String key, String displayName) {
        this.key = key;
        this.displayName = displayName;
    }

    public String displayName() {
        return displayName;
    }

    public static LogFormat fromKey(String key) {
        if (key == null) return null;

        for (LogFormat f : values()) {
            if (f.key.equalsIgnoreCase(key)) return f;
        }

        return null;
    }

    public static LogFormat parse(String raw) {
        LogFormat format = fromKey(raw);
        if (format == null && raw != null && !raw.isBlank()) {
            throw new IllegalArgumentException("Unknown log format: '" + raw + "'. Known formats: " + keys());
        }
        return format;
    }

    public static String keys() {
        StringBuilder sb = new StringBuilder();

        for (LogFormat f : values()) {
            if (!sb.isEmpty()) sb.append(", ");
            sb.append(f.key);
        }

        return sb.toString();
    }
}

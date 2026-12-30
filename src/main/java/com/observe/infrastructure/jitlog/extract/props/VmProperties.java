package com.observe.infrastructure.jitlog.extract.props;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;

public record VmProperties(Map<String, String> raw) {

    public VmProperties {
        raw = Map.copyOf(raw);
    }

    static VmProperties fromRawText(String rawText) {
        return new VmProperties(parseLines(rawText));
    }

    private static Map<String, String> parseLines(String rawText) {
        Map<String, String> result = new HashMap<>();
        if (rawText == null) {
            return result;
        }

        for (String line : rawText.split("\\R")) {
            String trimmed = line.trim();

            if (trimmed.isEmpty()) {
                continue;
            }

            int separatorIndex = trimmed.indexOf('=');
            if (separatorIndex > 0) {
                result.putIfAbsent(trimmed.substring(0, separatorIndex).trim(), trimmed.substring(separatorIndex + 1).trim());
            }
        }
        return result;
    }

    /**
     * Splits the java.class.path property into individual entries.
     * Handles both {@code ;}-separated (Windows) and {@code :}-separated (Unix)
     * class paths, and does not split on a ':' that is part of a Windows drive
     * prefix ({@code C:\} or {@code C:/}).
     */
    public Set<String> classPathEntries() {
        return JvmClassPathEntries.classPathEntries(raw.get("java.class.path"));
    }

    public String jdkInternalLambdaDumpProxyClasses() {
        return raw.get("jdk.internal.lambda.dumpProxyClasses");
    }
}
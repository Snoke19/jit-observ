package com.observe.domain.analysis.report.method;

import com.chrisnewland.jitwatch.model.Tag;
import lombok.extern.slf4j.Slf4j;

@Slf4j
public final class TagValues {

    private TagValues() {
    }

    public static String string(Tag tag, String attribute) {
        if (tag == null || tag.getAttributes() == null) return null;

        String value = tag.getAttributes().get(attribute);
        return value == null || value.isEmpty() ? null : value;
    }

    public static Long longValue(Tag tag, String attribute) {
        String value = string(tag, attribute);
        Long parsed = parseLong(value);

        if (parsed == null && value != null) {
            log.warn("Unparseable '{}' attribute on <{}> tag: '{}'", attribute, tag.getName(), value);
        }

        return parsed;
    }

    public static Boolean bool(Tag tag, String attribute) {
        return parseBool(string(tag, attribute));
    }

    public static Double stampSeconds(Tag tag) {
        if (tag == null) return null;

        String completed = string(tag, "stamp_completed");
        String plain = string(tag, "stamp");
        String value = completed != null ? completed : plain;
        if (value == null) return null;

        try {
            return Double.valueOf(value.trim());
        } catch (NumberFormatException notANumber) {
            log.warn("Unparseable '{}' attribute on <{}> tag: '{}'", completed != null ? "stamp_completed" : "stamp", tag.getName(), value);
            return null;
        }
    }

    private static Long parseLong(String raw) {
        if (raw == null || raw.isBlank()) return null;

        try {
            return Long.valueOf(raw.trim());
        } catch (NumberFormatException notANumber) {
            return null;
        }
    }

    private static Boolean parseBool(String raw) {
        if (raw == null) return null;

        if ("1".equals(raw) || "true".equalsIgnoreCase(raw)) return Boolean.TRUE;
        if ("0".equals(raw) || "false".equalsIgnoreCase(raw)) return Boolean.FALSE;

        return null;
    }
}
package com.observe.domain.analysis.report.methods;

import com.chrisnewland.jitwatch.model.Tag;
import lombok.extern.slf4j.Slf4j;

import java.util.Locale;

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

    public static Integer intValue(Tag tag, String attribute) {
        String value = string(tag, attribute);
        Integer parsed = parseInt(value);

        if (parsed == null && value != null) {
            log.warn("Unparseable '{}' attribute on <{}> tag: '{}'", attribute, tag.getName(), value);
        }

        return parsed;
    }

    public static Boolean bool(Tag tag, String attribute) {
        return parseBool(string(tag, attribute));
    }

    /**
     * Reads the {@code stamp} or {@code stamp_completed} attribute of a lifecycle tag
     * and returns it in milliseconds, preserving fractional precision.
     * HotSpot logs record these attributes in seconds; JITWatch event stamps are
     * already in milliseconds.
     */
    public static Double stampMillis(Tag tag) {
        if (tag == null) return null;

        String completed = string(tag, "stamp_completed");
        String plain = string(tag, "stamp");
        String value = completed != null ? completed : plain;
        if (value == null) return null;

        try {
            return Double.valueOf(value.trim()) * 1_000.0;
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

    private static Integer parseInt(String raw) {
        if (raw == null || raw.isBlank()) return null;

        try {
            return Integer.valueOf(raw.trim());
        } catch (NumberFormatException notANumber) {
            return null;
        }
    }

    private static Boolean parseBool(String raw) {
        if (raw == null) return null;

        String normalized = raw.trim().toLowerCase(Locale.ROOT);
        if ("1".equals(normalized) || "true".equals(normalized)) return Boolean.TRUE;
        if ("0".equals(normalized) || "false".equals(normalized)) return Boolean.FALSE;

        return null;
    }
}
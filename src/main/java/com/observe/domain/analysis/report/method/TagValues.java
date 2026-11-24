package com.observe.domain.analysis.report.method;

import com.chrisnewland.jitwatch.model.Tag;
import lombok.extern.slf4j.Slf4j;

import java.util.Locale;

/**
 * Reads JITWatch tag attributes defensively: an absent, blank or malformed
 * value becomes {@code null}, never an exception or a zero; a malformed
 * value is logged so the formatting error stays visible in the server log.
 */
@Slf4j
final class TagValues {

    private TagValues() {
    }

    static String string(Tag tag, String attribute) {
        if (tag == null) {
            return null;
        }
        String value = tag.getAttributes().get(attribute);
        return value == null || value.isEmpty() ? null : value;
    }

    static Integer integer(Tag tag, String attribute) {
        String value = string(tag, attribute);

        if (value == null) {
            return null;
        }

        try {
            return Integer.valueOf(value.trim());
        } catch (NumberFormatException notANumber) {
            log.warn("Unparseable '{}' attribute on <{}> tag: '{}'", attribute, tag.getName(), value);
            return null;
        }
    }

    static Long longValue(Tag tag, String attribute) {
        String value = string(tag, attribute);
        if (value == null) {
            return null;
        }

        try {
            return Long.valueOf(value.trim());
        } catch (NumberFormatException notANumber) {
            log.warn("Unparseable '{}' attribute on <{}> tag: '{}'", attribute, tag.getName(), value);
            return null;
        }
    }

    static Boolean bool(Tag tag, String attribute) {
        String value = string(tag, attribute);
        if (value == null) {
            return null;
        }

        if ("1".equals(value) || "true".equalsIgnoreCase(value)) {
            return Boolean.TRUE;
        }

        if ("0".equals(value) || "false".equalsIgnoreCase(value)) {
            return Boolean.FALSE;
        }

        return null;
    }

    static Double stampSeconds(Tag tag) {
        if (tag == null) {
            return null;
        }

        String completed = string(tag, "stamp_completed");
        String plain = string(tag, "stamp");
        String value = completed != null ? completed : plain;
        if (value == null) {
            return null;
        }

        try {
            return Double.valueOf(value.trim());
        } catch (NumberFormatException notANumber) {
            log.warn("Unparseable '{}' attribute on <{}> tag: '{}'",
                completed != null ? "stamp_completed" : "stamp", tag.getName(), value);
            return null;
        }
    }

    static String lower(String value) {
        return value == null ? null : value.toLowerCase(Locale.ROOT);
    }
}

package com.observe.infrastructure.jitlog.extract;

import com.chrisnewland.jitwatch.model.Tag;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import java.util.Locale;
import java.util.Map;

/**
 * Simple string and boolean attribute readers for JITWatch tags.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class TagStrings {

    public static String string(Tag tag, String attribute) {
        return stringAttribute(tag == null ? null : tag.getAttributes(), attribute);
    }

    public static String stringAttribute(Map<String, String> attributes, String attribute) {
        if (attributes == null) return null;
        String value = attributes.get(attribute);
        return value == null || value.isEmpty() ? null : value;
    }

    public static Boolean bool(Tag tag, String attribute) {
        return parseBool(string(tag, attribute));
    }

    private static Boolean parseBool(String raw) {
        if (raw == null) return null;

        String normalized = raw.trim().toLowerCase(Locale.ROOT);
        if ("1".equals(normalized) || "true".equals(normalized)) return Boolean.TRUE;
        if ("0".equals(normalized) || "false".equals(normalized)) return Boolean.FALSE;

        return null;
    }
}

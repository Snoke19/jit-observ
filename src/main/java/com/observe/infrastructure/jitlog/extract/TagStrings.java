package com.observe.infrastructure.jitlog.extract;

import com.chrisnewland.jitwatch.model.Tag;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import java.util.Locale;
import java.util.Map;

@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class TagStrings {

    private static final String TRUE_LITERAL = "true";
    private static final String FALSE_LITERAL = "false";
    private static final String TRUE_NUMERIC = "1";
    private static final String FALSE_NUMERIC = "0";

    public static String string(Tag tag, String attribute) {
        return stringAttribute(attributesOf(tag), attribute);
    }

    public static String stringAttribute(Map<String, String> attributes, String attribute) {
        if (attributes == null) return null;

        String value = attributes.get(attribute);
        return value == null || value.isEmpty() ? null : value;
    }

    public static Boolean bool(Tag tag, String attribute) {
        return boolAttribute(attributesOf(tag), attribute);
    }

    public static Boolean boolAttribute(Map<String, String> attributes, String attribute) {
        return parseBool(stringAttribute(attributes, attribute));
    }

    private static Map<String, String> attributesOf(Tag tag) {
        return tag == null ? null : tag.getAttributes();
    }

    private static Boolean parseBool(String raw) {
        if (raw == null) return null;

        String normalized = raw.trim().toLowerCase(Locale.ROOT);
        if (TRUE_NUMERIC.equals(normalized) || TRUE_LITERAL.equals(normalized)) return Boolean.TRUE;
        if (FALSE_NUMERIC.equals(normalized) || FALSE_LITERAL.equals(normalized)) return Boolean.FALSE;

        return null;
    }
}

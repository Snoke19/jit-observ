package com.observe.infrastructure.jitlog.extract;

import com.chrisnewland.jitwatch.model.Tag;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import java.util.Map;

@Slf4j
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class TagStamps {

    private static final String ATTR_STAMP = "stamp";
    private static final String ATTR_STAMP_COMPLETED = "stamp_completed";
    private static final String UNKNOWN_TAG_NAME = "unknown";
    private static final double SECONDS_TO_MILLIS = 1_000.0;

    public static Double stampMillis(Tag tag) {
        if (tag == null) return null;
        return stampMillis(tag.getAttributes(), tag.getName());
    }

    public static Double stampMillis(Map<String, String> attributes) {
        return stampMillis(attributes, UNKNOWN_TAG_NAME);
    }

    private static Double stampMillis(Map<String, String> attributes, String tagName) {
        if (attributes == null) return null;

        String attribute = preferredAttribute(attributes);
        String value = attributes.get(attribute);
        if (value == null) return null;

        return parseStampMillis(value, attribute, tagName);
    }

    private static String preferredAttribute(Map<String, String> attributes) {
        return attributes.containsKey(ATTR_STAMP_COMPLETED) ? ATTR_STAMP_COMPLETED : ATTR_STAMP;
    }

    private static Double parseStampMillis(String value, String attribute, String tagName) {
        try {
            double millis = Double.parseDouble(value.trim()) * SECONDS_TO_MILLIS;
            return Double.isFinite(millis) && millis >= 0 ? millis : null;
        } catch (NumberFormatException notANumber) {
            log.warn("Unparseable '{}' attribute on <{}> tag: '{}'", attribute, tagName, value);
            return null;
        }
    }
}

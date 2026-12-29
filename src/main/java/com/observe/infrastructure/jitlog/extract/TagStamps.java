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
    private static final double SECONDS_TO_MILLIS = 1_000.0;

    public static Double stampMillis(Tag tag) {
        if (tag == null) return null;
        return stampMillis(tag.getAttributes(), tag.getName());
    }

    public static Double stampMillis(Map<String, String> attributes) {
        return stampMillis(attributes, "unknown");
    }

    private static Double stampMillis(Map<String, String> attributes, String tagName) {
        if (attributes == null) return null;

        boolean hasCompleted = attributes.containsKey(ATTR_STAMP_COMPLETED);
        String selectedAttr = hasCompleted ? ATTR_STAMP_COMPLETED : ATTR_STAMP;
        String value = attributes.get(selectedAttr);
        if (value == null) return null;

        try {
            double millis = Double.parseDouble(value.trim()) * SECONDS_TO_MILLIS;
            return Double.isFinite(millis) && millis >= 0 ? millis : null;
        } catch (NumberFormatException notANumber) {
            log.warn("Unparseable '{}' attribute on <{}> tag: '{}'", selectedAttr, tagName, value);
            return null;
        }
    }
}

package com.observe.infrastructure.jitlog.extract;

import com.chrisnewland.jitwatch.model.Tag;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class TagStamps {

    private static final String ATTR_STAMP = "stamp";
    private static final String ATTR_STAMP_COMPLETED = "stamp_completed";
    private static final double SECONDS_TO_MILLIS = 1_000.0;

    public static Double stampMillis(Tag tag) {
        if (tag == null) return null;

        String completed = TagStrings.string(tag, ATTR_STAMP_COMPLETED);
        String plain = TagStrings.string(tag, ATTR_STAMP);
        String value = completed != null ? completed : plain;
        if (value == null) return null;

        try {
            double millis = Double.parseDouble(value.trim()) * SECONDS_TO_MILLIS;
            return Double.isFinite(millis) && millis >= 0 ? millis : null;
        } catch (NumberFormatException notANumber) {
            log.warn("Unparseable '{}' attribute on <{}> tag: '{}'",
                completed != null ? ATTR_STAMP_COMPLETED : ATTR_STAMP, tag.getName(), value);
            return null;
        }
    }
}

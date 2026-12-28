package com.observe.infrastructure.jitlog.extract;

import com.chrisnewland.jitwatch.model.Tag;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import java.util.Map;
import java.util.function.Function;

@Slf4j
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class TagNumbers {

    public static Long longValue(Tag tag, String attribute) {
        return parseTagAttribute(tag, attribute, TagNumbers::parseLong, "long");
    }

    public static Integer intValue(Tag tag, String attribute) {
        return parseTagAttribute(tag, attribute, TagNumbers::parseInt, "integer");
    }

    public static Integer intAttribute(Map<String, String> attributes, String attribute) {
        String value = TagStrings.stringAttribute(attributes, attribute);
        return parseValue(value, attribute, null, TagNumbers::parseInt, "integer");
    }

    private static <T> T parseTagAttribute(Tag tag, String attribute, Function<String, T> parser, String typeName) {
        String value = TagStrings.string(tag, attribute);
        return parseValue(value, attribute, tag == null ? null : tag.getName(), parser, typeName);
    }

    private static <T> T parseValue(String value, String attribute, String tagName, Function<String, T> parser, String typeName) {
        if (value == null) return null;

        try {
            return parser.apply(value.trim());
        } catch (NumberFormatException notANumber) {
            if (tagName != null) {
                log.warn("Unparseable {} '{}' attribute on <{}> tag: '{}'", typeName, attribute, tagName, value);
            } else {
                log.warn("Unparseable {} attribute '{}'", typeName, attribute);
            }
            return null;
        }
    }

    private static Long parseLong(String raw) {
        if (raw == null || raw.isBlank()) return null;
        return Long.valueOf(raw);
    }

    private static Integer parseInt(String raw) {
        if (raw == null || raw.isBlank()) return null;
        return Integer.valueOf(raw);
    }
}

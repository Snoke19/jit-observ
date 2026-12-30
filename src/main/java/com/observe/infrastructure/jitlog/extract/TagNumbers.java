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
        return parseTagAttribute(tag, attribute, Long::valueOf, "long");
    }

    public static Integer intValue(Tag tag, String attribute) {
        return parseTagAttribute(tag, attribute, Integer::valueOf, "integer");
    }

    public static Integer intAttribute(Map<String, String> attributes, String attribute) {
        String value = TagStrings.stringAttribute(attributes, attribute);
        return parseValue(value, attribute, null, Integer::valueOf, "integer");
    }

    private static <T> T parseTagAttribute(Tag tag, String attribute, Function<String, T> parser, String typeName) {
        String value = TagStrings.string(tag, attribute);
        return parseValue(value, attribute, tag == null ? null : tag.getName(), parser, typeName);
    }

    private static <T> T parseValue(String value, String attribute, String tagName, Function<String, T> parser, String typeName) {
        if (value == null) return null;

        String trimmed = value.trim();
        if (trimmed.isEmpty()) return null;

        try {
            return parser.apply(trimmed);
        } catch (NumberFormatException notANumber) {
            logUnparseable(attribute, tagName, typeName, value);
            return null;
        }
    }

    private static void logUnparseable(String attribute, String tagName, String typeName, String value) {
        if (tagName != null) {
            log.warn("Unparseable {} '{}' attribute on <{}> tag: '{}'", typeName, attribute, tagName, value);
        } else {
            log.warn("Unparseable {} attribute '{}'", typeName, attribute);
        }
    }
}

package com.observe.infrastructure.jitlog.extract.methods;

import com.chrisnewland.jitwatch.model.Tag;
import com.observe.domain.compiled_methods.model.CompilationKind;
import com.observe.domain.compiled_methods.model.Compiler;
import com.observe.domain.compiled_methods.model.Level;
import com.observe.infrastructure.jitlog.extract.TagNumbers;
import com.observe.infrastructure.jitlog.extract.TagStrings;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

import static com.chrisnewland.jitwatch.core.JITWatchConstants.*;

@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class CompilationTagSupport {

    public static Compiler compiler(Tag tag) {
        return compiler(attributes(tag));
    }

    public static Compiler compiler(Map<String, String> attributes) {
        return Compiler.classify(TagStrings.stringAttribute(attributes, ATTR_COMPILER));
    }

    public static CompilationKind kind(Tag tag) {
        return kind(attributes(tag));
    }

    public static CompilationKind kind(Map<String, String> attributes) {
        return CompilationKind.from(TagStrings.stringAttribute(attributes, ATTR_COMPILE_KIND));
    }

    public static Level level(Tag tag) {
        return level(attributes(tag));
    }

    public static Level level(Map<String, String> attributes) {
        return Level.fromValue(TagNumbers.intAttribute(attributes, ATTR_LEVEL)).orElse(null);
    }

    private static Map<String, String> attributes(Tag tag) {
        return tag == null ? null : tag.getAttributes();
    }

    static String failureReason(Tag tag) {
        if (tag == null || tag.getChildren() == null) return null;

        for (Tag child : tag.getChildren()) {
            if (child == null || !TAG_FAILURE.equals(child.getName())) continue;

            Map<String, String> attributes = child.getAttributes();
            String reason = attributes == null ? null : attributes.get(ATTR_REASON);

            return reason == null || reason.isBlank() ? null : reason.trim();
        }

        return null;
    }

    public static Map<String, String> unmodifiableCopy(Map<String, String> attributes) {
        if (attributes == null || attributes.isEmpty()) return Map.of();
        return Collections.unmodifiableMap(new LinkedHashMap<>(attributes));
    }
}

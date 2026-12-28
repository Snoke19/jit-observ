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
final class CompilationTagSupport {

    static Compiler compiler(Tag tag) {
        return Compiler.classify(TagStrings.string(tag, ATTR_COMPILER));
    }

    static CompilationKind kind(Tag tag) {
        return CompilationKind.from(TagStrings.string(tag, ATTR_COMPILE_KIND));
    }

    static Level level(Tag tag) {
        return Level.fromValue(TagNumbers.intValue(tag, ATTR_LEVEL)).orElse(null);
    }

    static String failureReason(Tag tag) {
        if (tag == null || tag.getChildren() == null) {
            return null;
        }

        for (Tag child : tag.getChildren()) {
            if (child == null || !TAG_FAILURE.equals(child.getName())) continue;

            Map<String, String> attributes = child.getAttributes();
            String reason = attributes == null ? null : attributes.get(ATTR_REASON);

            return reason == null || reason.isBlank() ? null : reason.trim();
        }

        return null;
    }

    static Map<String, String> copyOf(Map<String, String> attributes) {
        return attributes == null
            ? Map.of()
            : Collections.unmodifiableMap(new LinkedHashMap<>(attributes));
    }
}

package com.observe.infrastructure.jitlog.extract.info.sanitizer;

import java.util.List;
import java.util.Objects;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public record ClasspathLocationRule(Pattern pattern, String prefix) {

    public ClasspathLocationRule {
        Objects.requireNonNull(pattern, "pattern");
        Objects.requireNonNull(prefix, "prefix");
        if (pattern.matcher("").groupCount() < 1) {
            throw new IllegalArgumentException("Location rule requires a capture group");
        }
    }

    public static ClasspathLocationRule maven() {
        return matching("(?:^|/)[.]m2/repository/(.+)$", "maven:");
    }

    public static ClasspathLocationRule gradle() {
        return matching("(?:^|/)[.]gradle/caches/modules-2/files-2[.]1/(.+)$", "gradle:");
    }

    public static ClasspathLocationRule build() {
        return matching("(?:^|/)((?:target/classes|build/classes|out/production)(?:/.*)?)$", "");
    }

    public static ClasspathLocationRule matching(String regex, String prefix) {
        return new ClasspathLocationRule(Pattern.compile(regex, Pattern.CASE_INSENSITIVE), prefix);
    }

    public static List<ClasspathLocationRule> standardRules() {
        return List.of(maven(), gradle(), build());
    }

    public String apply(String path) {
        Matcher matcher = pattern.matcher(path);

        if (!matcher.find()) {
            return null;
        }

        String suffix = matcher.group(1);
        return suffix == null || suffix.isBlank() ? null : prefix + suffix;
    }
}

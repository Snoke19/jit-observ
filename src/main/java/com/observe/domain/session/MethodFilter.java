package com.observe.domain.session;

import com.observe.domain.analysis.model.methods.CompiledMethodInfo;

import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Predicates behind the methods list filters. Pure functions on a compiled
 * method so the same rules are testable without a service or a report file.
 */
public final class MethodFilter {

    private MethodFilter() {
    }

    public static boolean matchesAnyPackageFilter(String classSignature, List<String> tokens) {
        if (classSignature == null) {
            return false;
        }
        return tokens.stream().anyMatch(token -> classSignature.startsWith(token + "."));
    }

    public static boolean matchesSearchFilter(CompiledMethodInfo method, String word) {
        String needle = word == null ? "" : word.trim().toLowerCase();
        if (needle.isEmpty()) {
            return true;
        }

        String haystack = Stream.of(
                method.getMemberName(),
                method.getClassSignature(),
                method.getLastNmethodCompiler(),
                method.getLastCompilationKind(),
                method.getLastLevel())
            .filter(Objects::nonNull)
            .map(Object::toString)
            .map(String::toLowerCase)
            .collect(Collectors.joining(" "));

        return haystack.contains(needle);
    }
}

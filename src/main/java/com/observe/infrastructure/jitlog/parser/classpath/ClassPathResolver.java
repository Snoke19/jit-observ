package com.observe.infrastructure.jitlog.parser.classpath;

import com.observe.infrastructure.jitlog.extract.info.ClasspathLocationRule;
import com.observe.infrastructure.jitlog.extract.info.ClasspathLocationSanitizer;
import com.observe.infrastructure.jitlog.parser.JitLogPaths;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.*;

@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class ClassPathResolver {

    private static final ClasspathLocationSanitizer SANITIZER =
        new ClasspathLocationSanitizer(ClasspathLocationRule.standardRules());

    public static Resolved resolve(Set<String> javaClassPathEntries, String logDisplayName) {
        List<String> warnings = new ArrayList<>();
        Set<Path> resolvedLocations = new LinkedHashSet<>();

        for (String entry : javaClassPathEntries) {
            resolveEntry(entry, warnings).ifPresent(resolvedLocations::add);
        }

        if (resolvedLocations.isEmpty()) {
            warnings.add("No class locations were found in the JVM log (" + logDisplayName
                + "). Application classes may be missing unless available through another classpath.");
        }

        Set<String> resolvedLocationsStr = new LinkedHashSet<>(resolvedLocations.stream().map(Path::toString).toList());
        return new Resolved(resolvedLocationsStr, warnings);
    }

    private static Optional<Path> resolveEntry(String entry, List<String> warnings) {
        if (entry.indexOf('*') >= 0 || entry.indexOf('?') >= 0) {
            warnings.add("Skipped wildcard classpath entry from the JVM log: " + SANITIZER.sanitize(entry));
            return Optional.empty();
        }

        try {
            return resolve(Path.of(entry), entry, warnings);
        } catch (InvalidPathException e) {
            warnings.add("Skipped invalid classpath entry from the JVM log: " + SANITIZER.sanitize(entry));
            return Optional.empty();
        }
    }

    private static Optional<Path> resolve(Path path, String rawEntry, List<String> warnings) {
        if (!path.isAbsolute()) {
            warnings.add("Skipped relative classpath entry from the JVM log: " + SANITIZER.sanitize(rawEntry));
            return Optional.empty();
        }

        Path resolved = path.normalize();
        if (JitLogPaths.isFileOrDirectory(resolved)) return Optional.of(resolved);

        warnings.add("Skipped classpath entry from the JVM log that is not a readable directory or file: " + SANITIZER.sanitize(rawEntry));
        return Optional.empty();
    }

    public record Resolved(Set<String> locations, List<String> warnings) {

        public Resolved {
            locations = Collections.unmodifiableSet(new LinkedHashSet<>(Objects.requireNonNull(locations, "locations")));
            warnings = List.copyOf(Objects.requireNonNull(warnings, "warnings"));
        }
    }
}
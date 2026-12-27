package com.observe.domain.jitlog.parser.classpath;

import com.observe.domain.jitlog.util.ReadablePaths;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.*;

/**
 * Resolves JVM-log-reported classpath entries onto the local filesystem.
 * Entries that don't resolve become warnings, never exceptions — the log was
 * produced on a different machine, so a missing entry is expected, not fatal.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class ClassPathResolver {

    public static Resolved resolve(Set<String> javaClassPathEntries, String logDisplayName) {
        List<String> warnings = new ArrayList<>();
        Set<Path> resolvedLocations = new LinkedHashSet<>();

        for (String entry : javaClassPathEntries) {
            if (entry.indexOf('*') >= 0 || entry.indexOf('?') >= 0) {
                warnings.add("Skipped wildcard classpath entry from the JVM log: " + entry);
                continue;
            }

            Path path;
            try {
                path = Path.of(entry);
            } catch (InvalidPathException e) {
                warnings.add("Skipped invalid classpath entry from the JVM log: " + entry);
                continue;
            }

            Path resolved = resolve(path, entry, warnings);
            if (resolved != null) {
                resolvedLocations.add(resolved);
            }
        }

        if (resolvedLocations.isEmpty()) {
            warnings.add("No class locations were found in the JVM log (" + logDisplayName
                + "). Application classes may be missing unless available through another classpath.");
        }

        Set<String> resolvedLocationsStr = new LinkedHashSet<>(resolvedLocations.stream().map(Path::toString).toList());
        return new Resolved(resolvedLocationsStr, warnings);
    }

    private static Path resolve(Path path, String rawEntry, List<String> warnings) {
        if (!path.isAbsolute()) {
            warnings.add("Skipped relative classpath entry from the JVM log: " + rawEntry);
            return null;
        }
        Path resolved = path.normalize();
        if (ReadablePaths.isFileOrDirectory(resolved)) return resolved;

        warnings.add("Skipped classpath entry from the JVM log that is not a readable directory or file: " + rawEntry);
        return null;
    }

    public record Resolved(Set<String> locations, List<String> warnings) {

        public Resolved {
            locations = Collections.unmodifiableSet(new LinkedHashSet<>(Objects.requireNonNull(locations, "locations")));
            warnings = Collections.unmodifiableList(new ArrayList<>(Objects.requireNonNull(warnings, "warnings")));
        }
    }
}
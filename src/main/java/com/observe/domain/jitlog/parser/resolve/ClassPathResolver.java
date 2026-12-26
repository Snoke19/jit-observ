package com.observe.domain.jitlog.parser.resolve;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Resolves JVM-log-reported classpath entries onto the local filesystem.
 * Entries that don't resolve become warnings, never exceptions — the log was
 * produced on a different machine, so a missing entry is expected, not fatal.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class ClassPathResolver {

    public static Resolved resolve(Set<String> javaClassPathEntries, Path projectDirectory) {
        List<String> warnings = new ArrayList<>();
        Set<Path> resolvedLocations = new LinkedHashSet<>();
        boolean hasResolvedEntry = false;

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

            Path resolved = resolve(path, entry, projectDirectory, warnings);
            if (resolved != null) {
                resolvedLocations.add(resolved);
                hasResolvedEntry = true;
            }
        }

        return new Resolved(new ArrayList<>(resolvedLocations), warnings, hasResolvedEntry);
    }

    private static Path resolve(Path path, String rawEntry, Path projectDirectory, List<String> warnings) {
        Path resolved = (path.isAbsolute() ? path : projectDirectory.resolve(path)).toAbsolutePath().normalize();
        if ((Files.isDirectory(resolved) || Files.isRegularFile(resolved)) && Files.isReadable(resolved)) {
            return resolved;
        }
        warnings.add("Skipped classpath entry from the JVM log that is not a readable directory or file: " + rawEntry);
        return null;
    }

    public record Resolved(List<Path> locations, List<String> warnings, boolean hasResolvedEntry) {
    }
}
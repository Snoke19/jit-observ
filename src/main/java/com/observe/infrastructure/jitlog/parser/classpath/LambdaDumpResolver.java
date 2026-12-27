package com.observe.infrastructure.jitlog.parser.classpath;

import com.observe.infrastructure.jitlog.parser.JitLogPaths;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class LambdaDumpResolver {

    public static Optional<String> resolve(String rawPath, List<String> warnings) {
        Path path;
        try {
            path = Path.of(rawPath);
        } catch (InvalidPathException e) {
            warnings.add("Skipped invalid lambda proxy dump directory from the JVM log: " + rawPath);
            return Optional.empty();
        }

        if (!path.isAbsolute()) {
            warnings.add("Skipped relative lambda proxy dump directory from the JVM log: " + rawPath);
            return Optional.empty();
        }

        Path resolved = path.normalize();
        if (JitLogPaths.isDirectory(resolved)) {
            return Optional.of(resolved.toString());
        }

        warnings.add("Skipped lambda proxy dump directory from the JVM log that is not a readable directory: " + rawPath);
        return Optional.empty();
    }
}
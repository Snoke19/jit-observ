package com.observe.domain.jitlog.parser.resolve;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.List;

/**
 * Resolves the lambda proxy-class dump directory ({@code
 * jdk.internal.lambda.dumpProxyClasses}) recorded in the JVM log, so dumped
 * hidden-class {@code .class} files can be added as a class location.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class LambdaDumpResolver {

    public static Path resolve(String rawPath, Path projectDirectory, List<String> warnings) {
        Path path;
        try {
            path = Path.of(rawPath);
        } catch (InvalidPathException e) {
            warnings.add("Skipped invalid lambda proxy dump directory from the JVM log: " + rawPath);
            return null;
        }

        Path resolved = (path.isAbsolute() ? path : projectDirectory.resolve(path)).toAbsolutePath().normalize();
        if (Files.isDirectory(resolved) && Files.isReadable(resolved)) {
            return resolved;
        }

        warnings.add("Skipped lambda proxy dump directory from the JVM log that is not a readable directory: " + rawPath);
        return null;
    }
}
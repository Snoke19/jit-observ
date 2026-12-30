package com.observe.infrastructure.jitlog.extract.props.classpath;

import com.observe.infrastructure.jitlog.extract.info.sanitizer.ClasspathLocationRule;
import com.observe.infrastructure.jitlog.extract.info.sanitizer.ClasspathLocationSanitizer;
import com.observe.infrastructure.jitlog.parser.JitLogPaths;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class LambdaDumpResolver {

    private static final ClasspathLocationSanitizer SANITIZER =
        new ClasspathLocationSanitizer(ClasspathLocationRule.standardRules());

    public static Optional<String> resolve(String rawPath, List<String> warnings) {
        if (rawPath.indexOf('\0') >= 0) {
            warnings.add("Skipped invalid lambda proxy dump directory from the JVM log: " + SANITIZER.sanitize(rawPath));
            return Optional.empty();
        }

        if (!JitLogPaths.isAbsolute(rawPath)) {
            warnings.add("Skipped relative lambda proxy dump directory from the JVM log: " + SANITIZER.sanitize(rawPath));
            return Optional.empty();
        }

        try {
            Path resolved = Path.of(rawPath).normalize();
            if (JitLogPaths.isDirectory(resolved)) {
                return Optional.of(resolved.toString());
            }
        } catch (InvalidPathException e) {
            warnings.add("Skipped invalid lambda proxy dump directory from the JVM log: " + SANITIZER.sanitize(rawPath));
            return Optional.empty();
        }

        warnings.add("Skipped lambda proxy dump directory from the JVM log that is not a readable directory: " + SANITIZER.sanitize(rawPath));
        return Optional.empty();
    }
}
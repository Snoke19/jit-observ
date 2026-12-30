package com.observe.infrastructure.jitlog.extract.props.classpath;

import com.observe.infrastructure.jitlog.extract.info.sanitizer.ClasspathLocationSanitizer;
import com.observe.infrastructure.jitlog.parser.JitLogPaths;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.function.Function;
import java.util.function.Predicate;

@NoArgsConstructor(access = AccessLevel.PRIVATE)
final class PathEntryValidator {

    private static final ClasspathLocationSanitizer SANITIZER = ClasspathLocationSanitizer.STANDARD;

    static Optional<Path> validate(String entry,
                                   List<String> warnings,
                                   String label,
                                   String existenceDescription,
                                   Predicate<Path> existencePredicate,
                                   Function<String, Path> pathOf) {
        if (entry.indexOf('\0') >= 0) {
            warnings.add("Skipped invalid " + label + " from the JVM log: " + SANITIZER.sanitize(entry));
            return Optional.empty();
        }

        if (!JitLogPaths.isAbsolute(entry)) {
            warnings.add("Skipped relative " + label + " from the JVM log: " + SANITIZER.sanitize(entry));
            return Optional.empty();
        }

        try {
            Path resolved = pathOf.apply(entry).normalize();
            if (existencePredicate.test(resolved)) {
                return Optional.of(resolved);
            }
        } catch (InvalidPathException e) {
            warnings.add("Skipped invalid " + label + " from the JVM log: " + SANITIZER.sanitize(entry));
            return Optional.empty();
        }

        warnings.add("Skipped " + label + " from the JVM log that is not a readable " + existenceDescription + ": " + SANITIZER.sanitize(entry));
        return Optional.empty();
    }
}

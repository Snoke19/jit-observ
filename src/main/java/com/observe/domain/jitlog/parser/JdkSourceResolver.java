package com.observe.domain.jitlog.parser;

import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * Finds the JDK {@code src.zip} for optional JDK-source viewing, from the
 * {@code java.home} property recorded in the JVM log. Absence is a warning,
 * never an exception: source lookup is opt-in and unavailable sources don't
 * affect analysis correctness.
 */
final class JdkSourceResolver {

    private JdkSourceResolver() {
    }

    static Path resolve(String javaHome, Path projectDirectory, List<String> warnings) {
        final String remedy = ". JDK source viewing is unavailable unless sources are supplied separately.";

        Path jdkHome;
        try {
            jdkHome = projectDirectory.resolve(Path.of(javaHome)).toAbsolutePath().normalize();
        } catch (InvalidPathException e) {
            warnings.add("JDK sources requested, but the JDK home '" + javaHome + "' is not a valid path" + remedy);
            return null;
        }

        if (!Files.isDirectory(jdkHome) || !Files.isReadable(jdkHome)) {
            warnings.add("JDK sources requested, but the JDK home is not a readable directory: " + javaHome + remedy);
            return null;
        }

        Path archive = findSourceZip(jdkHome);
        if (archive == null) {
            warnings.add("JDK sources requested, but no readable src.zip was found under " + javaHome + remedy);
        }
        return archive;
    }

    private static Path findSourceZip(Path home) {
        List<Path> candidates = new ArrayList<>(List.of(
            home.resolve("lib/src.zip"),
            home.resolve("src.zip"),
            home.resolve("jre/src.zip"),
            home.resolve("jre/lib/src.zip")
        ));

        if (home.getFileName() != null && home.getFileName().toString().equalsIgnoreCase("jre")
            && home.getParent() != null) {
            candidates.add(home.getParent().resolve("src.zip"));
            candidates.add(home.getParent().resolve("lib/src.zip"));
        }

        return candidates.stream()
            .map(Path::normalize)
            .filter(path -> Files.isRegularFile(path) && Files.isReadable(path))
            .findFirst()
            .orElse(null);
    }
}
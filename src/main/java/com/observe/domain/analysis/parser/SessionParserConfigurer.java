package com.observe.domain.analysis.parser;

import com.chrisnewland.jitwatch.core.JITWatchConfig;
import com.chrisnewland.jitwatch.parser.ILogParser;
import com.observe.exception.SessionParseException;

import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.*;

public final class SessionParserConfigurer {

    private SessionParserConfigurer() {
    }

    public record ResolvedLocations(List<String> classLocations, List<String> sourceLocations, List<String> warnings) {
        public ResolvedLocations {
            classLocations = List.copyOf(classLocations);
            sourceLocations = List.copyOf(sourceLocations);
            warnings = List.copyOf(warnings);
        }
    }

    public static ResolvedLocations configure(ILogParser parser, Path logFile, AnalysisPropertiesConfiguration configuration) throws SessionParseException {
        Objects.requireNonNull(parser, "parser");
        Objects.requireNonNull(logFile, "logFile");

        if (configuration == null) {
            throw new SessionParseException("Session analysis configuration is null");
        }

        Path logDirectory = logFile.toAbsolutePath().normalize().getParent();
        if (logDirectory == null) {
            throw new SessionParseException("Cannot determine log directory: " + logFile);
        }

        Path workingDirectory = Path.of("").toAbsolutePath().normalize();
        Path projectDirectory = logDirectory;

        if (specified(configuration.getProjectDirectory())) {
            projectDirectory = resolve(configuration.getProjectDirectory(), workingDirectory, "Project directory");
            requireDirectory(projectDirectory, "Project directory");
        }

        Set<String> classes = validateLocations(configuration.getClassLocations(), projectDirectory, "Class location");
        Set<String> sources = validateLocations(configuration.getSourceLocations(), projectDirectory, "Source location");

        List<String> warnings = new ArrayList<>();
        Path artifactsDirectory = logDirectory;

        if (specified(configuration.getArtifactsDirectory())) {
            artifactsDirectory = resolve(configuration.getArtifactsDirectory(), projectDirectory, "Artifacts directory");
            requireDirectory(artifactsDirectory, "Artifacts directory");
        }

        for (String name : List.of("DUMP_LAMBDA_PROXY_CLASS_FILES", "DUMP_CLASS_FILES")) {
            Path dump = artifactsDirectory.resolve(name);

            if (Files.isDirectory(dump) && Files.isReadable(dump)) {
                classes.add(dump.toString());
            }
        }

        if (configuration.isIncludeJdkSources()) {
            // Optional enrichment: a broken JDK home or a missing src.zip must
            // not prevent a valid log from being parsed — warn instead.
            String home = specified(configuration.getJdkHome()) ? configuration.getJdkHome() : System.getProperty("java.home");

            Path jdkHome = resolveJdkHome(home, projectDirectory, warnings);

            if (jdkHome != null) {
                Path archive = findJdkSourceZip(jdkHome);

                if (archive == null) {
                    warnings.add("JDK sources requested, but no readable src.zip was found under " + jdkHome
                        + ". JDK source viewing is unavailable unless sources are supplied separately."
                    );
                } else {
                    sources.add(archive.toString());
                }
            }
        }

        if (classes.isEmpty()) {
            warnings.add("No class locations were configured. JDK classes may still resolve, "
                + "but application classes may be missing unless available to "
                + "the analyzer through another classpath."
            );
        }

        JITWatchConfig jitWatchConfig = parser.getConfig();
        jitWatchConfig.setClassLocations(new ArrayList<>(classes));
        jitWatchConfig.setSourceLocations(new ArrayList<>(sources));

        return new ResolvedLocations(new ArrayList<>(classes), new ArrayList<>(sources), warnings);
    }

    private static Set<String> validateLocations(List<String> values, Path base, String label) throws SessionParseException {
        Set<String> result = new LinkedHashSet<>();
        for (String value : values) {
            Path path = resolve(value, base, label);

            if (!Files.isReadable(path)) {
                throw new SessionParseException(label + " is not readable: " + path);
            }

            if (!Files.isDirectory(path)) {
                String filename = path.getFileName().toString().toLowerCase(Locale.ROOT);
                if (!Files.isRegularFile(path) || !(filename.endsWith(".jar") || filename.endsWith(".zip"))) {
                    throw new SessionParseException(label + " must be a directory or JAR/ZIP archive: " + path);
                }
            }

            result.add(path.toString());
        }
        return result;
    }

    private static Path resolve(String value, Path base, String label) throws SessionParseException {
        if (value == null || value.isBlank()) {
            throw new SessionParseException(label + " is null or blank");
        }

        try {
            return base.resolve(Path.of(value)).toAbsolutePath().normalize();
        } catch (InvalidPathException e) {
            throw new SessionParseException("Invalid " + label + ": " + value, e);
        }
    }

    private static void requireDirectory(Path path, String label) throws SessionParseException {
        if (!Files.isDirectory(path) || !Files.isReadable(path)) {
            throw new SessionParseException(label + " is not a readable directory: " + path);
        }
    }

    /**
     * Resolves the JDK home for the optional source enrichment, recording a
     * descriptive warning and returning null instead of failing when the home
     * is not a valid, readable directory. Relative values resolve against the
     * project directory, like every other configured location.
     *
     * @return the resolved JDK home, or null when it is unusable (warning added)
     */
    private static Path resolveJdkHome(String home, Path base, List<String> warnings) {
        final String remedy = ". JDK source viewing is unavailable unless sources are supplied separately.";

        Path resolved;
        try {
            resolved = base.resolve(Path.of(home)).toAbsolutePath().normalize();
        } catch (InvalidPathException e) {
            warnings.add("JDK sources requested, but the JDK home '" + home + "' is not a valid path" + remedy);
            return null;
        }

        if (!Files.isDirectory(resolved) || !Files.isReadable(resolved)) {
            warnings.add("JDK sources requested, but the JDK home is not a readable directory: " + resolved + remedy);
            return null;
        }

        return resolved;
    }

    private static boolean specified(String value) {
        return value != null && !value.isBlank();
    }

    static Path findJdkSourceZip(Path home) {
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

package com.observe.domain.analysis.parser.configuration;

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

    public static ResolvedLocations configure(ILogParser parser, Path logFile, ParseConfiguration configuration) throws SessionParseException {
        Objects.requireNonNull(parser, "parser");
        Objects.requireNonNull(logFile, "logFile");
        Objects.requireNonNull(configuration, "configuration");

        Path logDirectory = logFile.toAbsolutePath().normalize().getParent();
        if (logDirectory == null) {
            throw new SessionParseException("Cannot determine log directory: " + logFile);
        }

        Path workingDirectory = Path.of("").toAbsolutePath().normalize();
        Path projectDirectory = resolve(configuration.getProjectDirectory(), workingDirectory);
        requireDirectory(projectDirectory);

        Set<String> classes = new LinkedHashSet<>();
        Set<String> sources = new LinkedHashSet<>();
        List<String> warnings = new ArrayList<>();

        addIfReadableDirectory(projectDirectory.resolve("target/classes"), classes);
        addIfReadableDirectory(projectDirectory.resolve("src/main/java"), sources);

        for (String name : List.of("DUMP_LAMBDA_PROXY_CLASS_FILES", "DUMP_CLASS_FILES")) {
            addIfReadableDirectory(projectDirectory.resolve(name), classes);
        }

        Path jdkHome = resolveJdkHome(configuration.getJdkHome(), projectDirectory, warnings);
        if (jdkHome != null) {
            Path archive = findJdkSourceZip(jdkHome);
            if (archive == null) {
                warnings.add("JDK sources requested, but no readable src.zip was found under " + jdkHome
                    + ". JDK source viewing is unavailable unless sources are supplied separately.");
            } else {
                sources.add(archive.toString());
            }
        }

        if (classes.isEmpty()) {
            warnings.add("No class locations were found under " + projectDirectory
                + ". Application classes may be missing unless available through another classpath.");
        }

        JITWatchConfig jitWatchConfig = parser.getConfig();
        jitWatchConfig.setClassLocations(new ArrayList<>(classes));
        jitWatchConfig.setSourceLocations(new ArrayList<>(sources));

        return new ResolvedLocations(new ArrayList<>(classes), new ArrayList<>(sources), warnings);
    }

    private static void addIfReadableDirectory(Path path, Set<String> target) {
        if (Files.isDirectory(path) && Files.isReadable(path)) {
            target.add(path.normalize().toString());
        }
    }

    private static Path resolve(String value, Path base) throws SessionParseException {
        try {
            return base.resolve(Path.of(value)).toAbsolutePath().normalize();
        } catch (InvalidPathException e) {
            throw new SessionParseException("Invalid Project directory: " + value, e);
        }
    }

    private static void requireDirectory(Path path) throws SessionParseException {
        if (!Files.isDirectory(path) || !Files.isReadable(path)) {
            throw new SessionParseException("Project directory is not a readable directory: " + path);
        }
    }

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

    private static Path findJdkSourceZip(Path home) {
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

    public record ResolvedLocations(List<String> classLocations, List<String> sourceLocations, List<String> warnings) {
        public ResolvedLocations {
            classLocations = List.copyOf(classLocations);
            sourceLocations = List.copyOf(sourceLocations);
            warnings = List.copyOf(warnings);
        }
    }
}
package com.observe.domain.jitlog.parser;

import com.chrisnewland.jitwatch.core.JITWatchConfig;
import com.chrisnewland.jitwatch.parser.ILogParser;
import com.observe.exception.SessionParseException;

import javax.xml.stream.XMLStreamException;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.*;

import static com.observe.domain.jitlog.extract.LogClasspathExtractor.*;

public final class ParserConfigurer {

    private ParserConfigurer() {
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
        Path projectDirectory = resolve(configuration.projectDirectory(), workingDirectory);
        requireDirectory(projectDirectory);

        Set<String> sources = new LinkedHashSet<>();
        List<String> warnings = new ArrayList<>();

        addIfReadableDirectory(projectDirectory.resolve("src/main/java"), sources);

        Optional<String> javaHome = Optional.empty();
        Optional<String> lambdaProxyDumpDirectory = Optional.empty();
        Set<String> javaClassPathEntries = Collections.emptySet();
        boolean propertiesReadable = true;
        try {
            javaHome = readProperty(logFile, JAVA_HOME);
            javaClassPathEntries = readClassPathEntries(logFile, JAVA_CLASS_PATH);
            lambdaProxyDumpDirectory = readProperty(logFile, LAMBDA_DUMP_PROXY_CLASSES);
        } catch (IOException | XMLStreamException e) {
            propertiesReadable = false;
            warnings.add("Could not read JVM log properties (" + logFile.getFileName() + "): " + e.getMessage());
        }

        if (javaHome.isPresent()) {
            Path jdkHome = resolveJdkHome(javaHome.get(), projectDirectory, warnings);
            if (jdkHome != null) {
                Path archive = findJdkSourceZip(jdkHome);
                if (archive == null) {
                    warnings.add("JDK sources requested, but no readable src.zip was found under " + jdkHome
                        + ". JDK source viewing is unavailable unless sources are supplied separately.");
                } else {
                    sources.add(archive.toString());
                }
            }
        }

        boolean hasResolvedClassPathEntry = false;
        Set<Path> resolvedClassLocations = new LinkedHashSet<>();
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
            Path resolved = resolveClassLocation(path, projectDirectory, warnings);
            if (resolved != null) {
                resolvedClassLocations.add(resolved);
                hasResolvedClassPathEntry = true;
            }
        }

        if (lambdaProxyDumpDirectory.isPresent()) {
            try {
                Path resolved = resolveLambdaDumpDirectory(
                    Path.of(lambdaProxyDumpDirectory.get()),
                    projectDirectory,
                    warnings
                );
                if (resolved != null) {
                    resolvedClassLocations.add(resolved);
                }
            } catch (InvalidPathException e) {
                warnings.add("Skipped invalid lambda proxy dump directory from the JVM log: " + lambdaProxyDumpDirectory.get());
            }
        }

        List<String> classLocations = new ArrayList<>(resolvedClassLocations.stream().map(Path::toString).toList());

        if (propertiesReadable && !hasResolvedClassPathEntry) {
            warnings.add("No class locations were found in the JVM log (" + logFile.getFileName()
                + "). Application classes may be missing unless available through another classpath.");
        }

        JITWatchConfig jitWatchConfig = parser.getConfig();
        jitWatchConfig.setClassLocations(new ArrayList<>(classLocations));
        jitWatchConfig.setSourceLocations(new ArrayList<>(sources));

        return new ResolvedLocations(classLocations, new ArrayList<>(sources), warnings);
    }

    private static Path resolveClassLocation(Path path, Path projectDirectory, List<String> warnings) {
        Path resolved = (path.isAbsolute() ? path : projectDirectory.resolve(path)).toAbsolutePath().normalize();
        if ((Files.isDirectory(resolved) || Files.isRegularFile(resolved)) && Files.isReadable(resolved)) {
            return resolved;
        }
        warnings.add("Skipped classpath entry from the JVM log that is not a readable directory or file: " + resolved);
        return null;
    }

    private static Path resolveLambdaDumpDirectory(Path path, Path projectDirectory, List<String> warnings) {
        Path resolved = (path.isAbsolute() ? path : projectDirectory.resolve(path)).toAbsolutePath().normalize();
        if (Files.isDirectory(resolved) && Files.isReadable(resolved)) {
            return resolved;
        }
        warnings.add("Skipped lambda proxy dump directory from the JVM log that is not a readable directory: "
            + resolved);
        return null;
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
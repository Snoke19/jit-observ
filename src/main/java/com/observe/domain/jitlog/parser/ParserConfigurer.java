package com.observe.domain.jitlog.parser;

import com.chrisnewland.jitwatch.core.JITWatchConfig;
import com.chrisnewland.jitwatch.parser.ILogParser;
import com.observe.exception.SessionParseException;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import javax.xml.stream.XMLStreamException;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.*;

import static com.observe.domain.jitlog.extract.LogClasspathExtractor.*;

/**
 * Coordinates the per-parse configuration of an {@link ILogParser}: resolves
 * class locations, JDK sources and the project's own {@code src/main/java}
 * from the JVM log and the request-supplied project directory, delegating
 * each concern to its own resolver ({@link ClassPathResolver},
 * {@link JdkSourceResolver}, {@link LambdaDumpResolver}) and merging their
 * warnings. See each resolver for how it handles unresolvable input — the
 * consistent rule across all of them is "warn, never throw," since the log
 * was produced on a different machine and missing locations are expected.
 *
 * <p>Client-facing errors and warnings are built from caller-supplied names
 * ({@code logDisplayName}, {@code configuration.projectDirectory()}) and raw
 * log properties, never staged temp filenames or server-resolved paths.</p>
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class ParserConfigurer {

    public static ResolvedLocations configure(ILogParser parser,
                                              Path logFile,
                                              ParseConfiguration configuration,
                                              String logDisplayName) throws SessionParseException {
        Objects.requireNonNull(parser, "parser");
        Objects.requireNonNull(logFile, "logFile");
        Objects.requireNonNull(configuration, "configuration");
        Objects.requireNonNull(logDisplayName, "logDisplayName");

        Path workingDirectory = Path.of("").toAbsolutePath().normalize();
        Path projectDirectory = resolveProjectDirectory(configuration.projectDirectory(), workingDirectory);
        requireDirectory(projectDirectory, configuration.projectDirectory());

        Set<String> sources = new LinkedHashSet<>();
        List<String> warnings = new ArrayList<>();
        addIfReadableDirectory(projectDirectory.resolve("src/main/java"), sources);

        LogProperties properties = readLogProperties(logFile, logDisplayName, warnings);

        if (properties.javaHome().isPresent()) {
            Path archive = JdkSourceResolver.resolve(properties.javaHome().get(), projectDirectory, warnings);
            if (archive != null) {
                sources.add(archive.toString());
            }
        }

        ClassPathResolver.Resolved classPath = ClassPathResolver.resolve(properties.javaClassPathEntries(), projectDirectory);
        warnings.addAll(classPath.warnings());

        Set<Path> classLocations = new LinkedHashSet<>(classPath.locations());

        if (properties.lambdaProxyDumpDirectory().isPresent()) {
            Path resolved = LambdaDumpResolver.resolve(properties.lambdaProxyDumpDirectory().get(), projectDirectory, warnings);
            if (resolved != null) {
                classLocations.add(resolved);
            }
        }

        List<String> classLocationStrings = classLocations.stream().map(Path::toString).toList();

        if (properties.readable() && !classPath.hasResolvedEntry()) {
            warnings.add("No class locations were found in the JVM log (" + logDisplayName
                + "). Application classes may be missing unless available through another classpath.");
        }

        JITWatchConfig jitWatchConfig = parser.getConfig();
        jitWatchConfig.setClassLocations(new ArrayList<>(classLocationStrings));
        jitWatchConfig.setSourceLocations(new ArrayList<>(sources));

        return new ResolvedLocations(classLocationStrings, new ArrayList<>(sources), warnings);
    }

    private static LogProperties readLogProperties(Path logFile, String logDisplayName, List<String> warnings) {
        try {
            Optional<String> javaHome = readProperty(logFile, JAVA_HOME);
            Set<String> javaClassPathEntries = readClassPathEntries(logFile, JAVA_CLASS_PATH);
            Optional<String> lambdaProxyDumpDirectory = readProperty(logFile, LAMBDA_DUMP_PROXY_CLASSES);
            return new LogProperties(javaHome, javaClassPathEntries, lambdaProxyDumpDirectory, true);
        } catch (IOException e) {
            // Do not include e.getMessage(): file I/O exceptions embed the staged temp file path.
            warnings.add("Could not read JVM log properties (" + logDisplayName + ")");
            return new LogProperties(Optional.empty(), Set.of(), Optional.empty(), false);
        } catch (XMLStreamException e) {
            warnings.add("Could not read JVM log properties (" + logDisplayName + "): " + e.getMessage());
            return new LogProperties(Optional.empty(), Set.of(), Optional.empty(), false);
        }
    }

    private static void addIfReadableDirectory(Path path, Set<String> target) {
        if (Files.isDirectory(path) && Files.isReadable(path)) {
            target.add(path.normalize().toString());
        }
    }

    private static Path resolveProjectDirectory(String value, Path base) throws SessionParseException {
        try {
            return base.resolve(Path.of(value)).toAbsolutePath().normalize();
        } catch (InvalidPathException e) {
            throw new SessionParseException(SessionParseException.Kind.INVALID_INPUT,
                "Invalid Project directory: " + value, e);
        }
    }

    private static void requireDirectory(Path resolvedDirectory, String requestedDirectory) throws SessionParseException {
        if (!Files.isDirectory(resolvedDirectory) || !Files.isReadable(resolvedDirectory)) {
            throw new SessionParseException(SessionParseException.Kind.INVALID_INPUT,
                "Project directory is not a readable directory: " + requestedDirectory);
        }
    }

    /**
     * The subset of the JVM log's {@code <properties>} block this configurer needs.
     */
    private record LogProperties(Optional<String> javaHome,
                                 Set<String> javaClassPathEntries,
                                 Optional<String> lambdaProxyDumpDirectory,
                                 boolean readable) {
    }

    public record ResolvedLocations(List<String> classLocations, List<String> sourceLocations, List<String> warnings) {
        public ResolvedLocations {
            classLocations = List.copyOf(classLocations);
            sourceLocations = List.copyOf(sourceLocations);
            warnings = List.copyOf(warnings);
        }
    }
}
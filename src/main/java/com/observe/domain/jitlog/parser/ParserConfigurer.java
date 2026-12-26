package com.observe.domain.jitlog.parser;

import com.chrisnewland.jitwatch.core.JITWatchConfig;
import com.chrisnewland.jitwatch.parser.ILogParser;
import com.observe.domain.jitlog.parser.resolve.ClassPathResolver;
import com.observe.domain.jitlog.parser.resolve.LambdaDumpResolver;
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
import static com.observe.exception.SessionParseException.Kind.STORAGE_ERROR;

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

        ResolvedLocations locations = resolve(logFile, configuration, logDisplayName);
        applyLocations(parser, locations);
        return locations;
    }

    static void applyLocations(ILogParser parser, ResolvedLocations locations) {
        JITWatchConfig jitWatchConfig = parser.getConfig();
        jitWatchConfig.setClassLocations(new ArrayList<>(locations.classLocations()));
    }

    /**
     * Resolves filesystem locations without creating or modifying a JITWatch parser.
     */
    public static ResolvedLocations resolve(Path logFile, ParseConfiguration configuration, String logDisplayName) throws SessionParseException {
        Objects.requireNonNull(logFile, "logFile");
        Objects.requireNonNull(configuration, "configuration");
        Objects.requireNonNull(logDisplayName, "logDisplayName");

        Path workingDirectory = Path.of("").toAbsolutePath().normalize();
        Path projectDirectory = resolveProjectDirectory(configuration.projectDirectory(), workingDirectory);
        requireDirectory(projectDirectory, configuration.projectDirectory());

        List<String> warnings = new ArrayList<>();
        LogProperties properties = readLogProperties(logFile, logDisplayName, warnings);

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

        return new ResolvedLocations(classLocationStrings, warnings);
    }

    private static LogProperties readLogProperties(Path logFile, String logDisplayName, List<String> warnings) throws SessionParseException {
        try {
            Map<String, String> properties = readConfigurationProperties(logFile);

            return new LogProperties(
                classPathEntries(properties.get(JAVA_CLASS_PATH)),
                Optional.ofNullable(properties.get(LAMBDA_DUMP_PROXY_CLASSES)),
                true
            );
        } catch (IOException e) {
            throw new SessionParseException(STORAGE_ERROR, "Could not read JVM log properties (" + logDisplayName + ")", e);
        } catch (XMLStreamException e) {
            warnings.add("Could not read JVM log properties (" + logDisplayName + ")");
            return new LogProperties(Set.of(), Optional.empty(), false);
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
    private record LogProperties(Set<String> javaClassPathEntries,
                                 Optional<String> lambdaProxyDumpDirectory,
                                 boolean readable) {
    }

    public record ResolvedLocations(List<String> classLocations, List<String> warnings) {
        public ResolvedLocations {
            classLocations = List.copyOf(classLocations);
            warnings = List.copyOf(warnings);
        }
    }
}
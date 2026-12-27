package com.observe.domain.jitlog.parser.classpath;

import com.observe.exception.SessionParseException;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import javax.xml.stream.XMLStreamException;
import java.io.IOException;
import java.nio.file.Path;
import java.util.*;

import static com.observe.domain.jitlog.extract.LogClasspathExtractor.*;
import static com.observe.exception.SessionParseException.Kind.PARSE_FAILURE;
import static com.observe.exception.SessionParseException.Kind.STORAGE_ERROR;

@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class ClassLocationConfigurer {

    public static ResolvedLocations configure(Path logFile, String logDisplayName) throws SessionParseException {
        Objects.requireNonNull(logFile, "logFile");
        Objects.requireNonNull(logDisplayName, "logDisplayName");

        LogProperties properties = readLogProperties(logFile, logDisplayName);
        ClassPathResolver.Resolved classPath = ClassPathResolver.resolve(properties.javaClassPathEntries(), logDisplayName);

        List<String> warnings = new ArrayList<>(classPath.warnings());
        if (properties.lambdaProxyDumpDirectory().isPresent()) {
            Optional<String> resolved = LambdaDumpResolver.resolve(properties.lambdaProxyDumpDirectory().get(), warnings);
            resolved.ifPresent(classPath.locations()::add);
        }

        return new ResolvedLocations(classPath.locations(), warnings);
    }

    private static LogProperties readLogProperties(Path logFile, String logDisplayName) throws SessionParseException {
        try {
            Map<String, String> properties = readConfigurationProperties(logFile);
            Set<String> classPathEntries = classPathEntries(properties.get(JAVA_CLASS_PATH));
            Optional<String> lambdaProxyDumpDirectory = Optional.ofNullable(properties.get(LAMBDA_DUMP_PROXY_CLASSES));

            return new LogProperties(classPathEntries, lambdaProxyDumpDirectory);
        } catch (IOException e) {
            throw new SessionParseException(STORAGE_ERROR, "Could not read JVM log properties (" + logDisplayName + ")", e);
        } catch (XMLStreamException e) {
            throw new SessionParseException(PARSE_FAILURE, "Invalid JVM log XML (" + logDisplayName + ")", e);
        }
    }

    private record LogProperties(Set<String> javaClassPathEntries, Optional<String> lambdaProxyDumpDirectory) {
    }

    public record ResolvedLocations(Set<String> classLocations, List<String> warnings) {
    }
}
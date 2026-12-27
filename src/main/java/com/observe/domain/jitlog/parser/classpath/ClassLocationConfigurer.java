package com.observe.domain.jitlog.parser.classpath;

import com.observe.domain.jitlog.extract.JvmLogHeaderReader;
import com.observe.domain.jitlog.extract.VmProperties;
import com.observe.exception.SessionParseException;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import javax.xml.stream.XMLStreamException;
import java.io.IOException;
import java.nio.file.Path;
import java.util.*;

import static com.observe.exception.SessionParseException.Kind.PARSE_FAILURE;
import static com.observe.exception.SessionParseException.Kind.STORAGE_ERROR;

@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class ClassLocationConfigurer {

    public static ResolvedLocations configure(Path logFile, String logDisplayName) throws SessionParseException {
        Objects.requireNonNull(logFile, "logFile");
        Objects.requireNonNull(logDisplayName, "logDisplayName");

        LogProperties properties = readLogProperties(logFile, logDisplayName);
        ClassPathResolver.Resolved classPath = ClassPathResolver.resolve(properties.javaClassPathEntries(), logDisplayName);

        Set<String> classLocations = new LinkedHashSet<>(classPath.locations());
        List<String> warnings = new ArrayList<>(classPath.warnings());
        if (properties.lambdaProxyDumpDirectory().isPresent()) {
            Optional<String> resolved = LambdaDumpResolver.resolve(properties.lambdaProxyDumpDirectory().get(), warnings);
            resolved.ifPresent(classLocations::add);
        }

        return new ResolvedLocations(classLocations, warnings);
    }

    private static LogProperties readLogProperties(Path logFile, String logDisplayName) throws SessionParseException {
        try {
            Optional<JvmLogHeaderReader.JvmLogHeader> header = JvmLogHeaderReader.readHeader(logFile);
            if (header.isEmpty()) {
                throw new SessionParseException(PARSE_FAILURE, "JVM log has no header (" + logDisplayName + ")");
            }

            VmProperties vmProperties = header.get().vmArguments().properties();
            Set<String> classPathEntries = vmProperties.classPathEntries();
            Optional<String> lambdaProxyDumpDirectory = Optional.ofNullable(vmProperties.jdkInternalLambdaDumpProxyClasses());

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

        public ResolvedLocations {
            classLocations = Collections.unmodifiableSet(new LinkedHashSet<>(Objects.requireNonNull(classLocations, "classLocations")));
            warnings = Collections.unmodifiableList(new ArrayList<>(Objects.requireNonNull(warnings, "warnings")));
        }
    }
}
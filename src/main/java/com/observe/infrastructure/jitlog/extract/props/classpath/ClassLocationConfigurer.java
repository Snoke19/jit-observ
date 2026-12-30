package com.observe.infrastructure.jitlog.extract.props.classpath;

import com.observe.exception.SessionParseException;
import com.observe.infrastructure.jitlog.extract.props.JvmLogHeaderReader;
import com.observe.infrastructure.jitlog.extract.props.VmProperties;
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

    public static ClassLocations configure(Path logFile, String logDisplayName) throws SessionParseException {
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

        return new ClassLocations(classLocations, warnings);
    }

    private static LogProperties readLogProperties(Path logFile, String logDisplayName) throws SessionParseException {
        try {
            VmProperties vmProperties = JvmLogHeaderReader.readHeader(logFile)
                .map(JvmLogHeaderReader.JvmLogHeader::vmArguments)
                .map(JvmLogHeaderReader.VmArguments::properties)
                .orElse(null);

            Set<String> classPathEntries = vmProperties == null ? Set.of() : vmProperties.classPathEntries();
            Optional<String> lambdaProxyDumpDirectory = vmProperties == null
                ? Optional.empty()
                : Optional.ofNullable(vmProperties.jdkInternalLambdaDumpProxyClasses());

            return new LogProperties(classPathEntries, lambdaProxyDumpDirectory);
        } catch (IOException e) {
            throw new SessionParseException(STORAGE_ERROR, "Could not read JVM log properties (" + logDisplayName + ")", e);
        } catch (XMLStreamException e) {
            throw new SessionParseException(PARSE_FAILURE, "Invalid JVM log XML (" + logDisplayName + ")", e);
        }
    }

    private record LogProperties(Set<String> javaClassPathEntries, Optional<String> lambdaProxyDumpDirectory) {
    }
}
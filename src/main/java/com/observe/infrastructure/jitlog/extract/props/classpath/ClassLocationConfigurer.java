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
        return configureWithHeader(logFile, logDisplayName).locations();
    }

    public static Configured configureWithHeader(Path logFile, String logDisplayName) throws SessionParseException {
        Objects.requireNonNull(logFile, "logFile");
        Objects.requireNonNull(logDisplayName, "logDisplayName");

        Optional<JvmLogHeaderReader.JvmLogHeader> jvmLogHeader = readLogHeader(logFile, logDisplayName);
        LogProperties properties = readLogProperties(jvmLogHeader.orElse(null));
        ClassPathResolver.Resolved classPath = ClassPathResolver.resolve(properties.javaClassPathEntries(), logDisplayName);

        Set<String> classLocations = new LinkedHashSet<>(classPath.locations());
        List<String> warnings = new ArrayList<>(classPath.warnings());
        if (properties.lambdaProxyDumpDirectory().isPresent()) {
            Optional<String> resolved = LambdaDumpResolver.resolve(properties.lambdaProxyDumpDirectory().get(), warnings);
            resolved.ifPresent(classLocations::add);
        }

        return new Configured(new ClassLocations(classLocations, warnings), jvmLogHeader);
    }

    private static Optional<JvmLogHeaderReader.JvmLogHeader> readLogHeader(Path logFile, String logDisplayName) throws SessionParseException {
        try {
            return JvmLogHeaderReader.readHeader(logFile);
        } catch (IOException e) {
            throw new SessionParseException(STORAGE_ERROR, "Could not read JVM log properties (" + logDisplayName + ")", e);
        } catch (XMLStreamException e) {
            throw new SessionParseException(PARSE_FAILURE, "Invalid JVM log XML (" + logDisplayName + ")", e);
        }
    }

    private static LogProperties readLogProperties(JvmLogHeaderReader.JvmLogHeader jvmLogHeader) {
        JvmLogHeaderReader.VmArguments vmArguments = jvmLogHeader == null ? null : jvmLogHeader.vmArguments();
        VmProperties vmProperties = vmArguments == null ? null : vmArguments.properties();

        Set<String> classPathEntries = vmProperties == null ? Set.of() : vmProperties.classPathEntries();
        Optional<String> lambdaProxyDumpDirectory = vmProperties == null
            ? Optional.empty()
            : Optional.ofNullable(vmProperties.jdkInternalLambdaDumpProxyClasses());

        return new LogProperties(classPathEntries, lambdaProxyDumpDirectory);
    }

    private record LogProperties(Set<String> javaClassPathEntries, Optional<String> lambdaProxyDumpDirectory) {
    }

    public record Configured(ClassLocations locations, Optional<JvmLogHeaderReader.JvmLogHeader> jvmLogHeader) {

        public Configured {
            Objects.requireNonNull(locations, "locations");
            Objects.requireNonNull(jvmLogHeader, "jvmLogHeader");
        }
    }
}
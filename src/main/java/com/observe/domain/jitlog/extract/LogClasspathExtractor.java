package com.observe.domain.jitlog.extract;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import javax.xml.stream.XMLInputFactory;
import javax.xml.stream.XMLStreamConstants;
import javax.xml.stream.XMLStreamException;
import javax.xml.stream.XMLStreamReader;
import java.io.BufferedInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.*;
import java.util.function.Consumer;

@NoArgsConstructor(access = AccessLevel.PRIVATE)
public class LogClasspathExtractor {

    public final static String SUN_BOOT_LIBRARY_PATH = "sun.boot.library.path=";
    public final static String JAVA_LIBRARY_PATH = "java.library.path=";
    public final static String JAVA_CLASS_PATH = "java.class.path=";
    public final static String LAMBDA_DUMP_PROXY_CLASSES = "jdk.internal.lambda.dumpProxyClasses=";

    public final static String PROPERTIES_FIELD = "properties";

    private static final int READ_BUFFER_SIZE = 8192;

    public static Map<String, String> readConfigurationProperties(Path logFile) throws IOException, XMLStreamException {
        Map<String, String> properties = new LinkedHashMap<>();
        readPropertyLines(logFile, line -> {
            for (String prefix : Set.of(JAVA_CLASS_PATH, LAMBDA_DUMP_PROXY_CLASSES)) {
                if (line.startsWith(prefix)) {
                    String value = line.substring(prefix.length()).trim();
                    if (!value.isEmpty()) properties.putIfAbsent(prefix, value);
                }
            }
        });
        return Map.copyOf(properties);
    }

    public static Set<Path> readClassPaths(Path logFilePath, String prefix) throws IOException, XMLStreamException {
        return readClassPaths(logFilePath, prefix, null);
    }

    public static Set<Path> readClassPaths(Path logFilePath, String prefix, String separator) throws IOException, XMLStreamException {
        Set<Path> paths = new LinkedHashSet<>();
        for (String entry : readClassPathEntries(logFilePath, prefix, separator)) {
            if (isWildcard(entry)) {
                continue;
            }
            try {
                paths.add(Path.of(entry));
            } catch (InvalidPathException ignored) {
                // A malformed classpath entry must not fail the whole log analysis.
            }
        }
        return paths;
    }

    public static Set<String> readClassPathEntries(Path logFilePath, String prefix) throws IOException, XMLStreamException {
        return readClassPathEntries(logFilePath, prefix, null);
    }

    public static Set<String> classPathEntries(String value) {
        Set<String> entries = new LinkedHashSet<>();
        if (value != null) splitPath(value, detectSeparator(value), entries);
        return java.util.Collections.unmodifiableSet(entries);
    }

    private static Set<String> readClassPathEntries(Path logFilePath, String prefix, String separator) throws IOException, XMLStreamException {
        Set<String> entries = new LinkedHashSet<>();
        readPropertyLines(logFilePath, line -> {
            if (line.startsWith(prefix)) {
                String value = line.substring(prefix.length());
                String actualSeparator = separator != null ? separator : detectSeparator(value);
                splitPath(value, actualSeparator, entries);
            }
        });
        return entries;
    }

    public static Optional<String> readProperty(Path logFilePath, String prefix) throws IOException, XMLStreamException {
        String[] value = new String[1];
        readPropertyLines(logFilePath, line -> {
            if (value[0] == null && line.startsWith(prefix)) {
                String candidate = line.substring(prefix.length()).trim();
                if (!candidate.isEmpty()) {
                    value[0] = candidate;
                }
            }
        });
        return Optional.ofNullable(value[0]);
    }

    private static void readPropertyLines(Path logFilePath, Consumer<String> lineConsumer) throws IOException, XMLStreamException {
        BasicFileAttributes attributes = Files.readAttributes(logFilePath, BasicFileAttributes.class);

        if (!attributes.isRegularFile() || attributes.size() == 0) {
            return;
        }

        XMLInputFactory factory = XMLInputFactory.newFactory();
        factory.setProperty(XMLInputFactory.SUPPORT_DTD, false);
        factory.setProperty(XMLInputFactory.IS_SUPPORTING_EXTERNAL_ENTITIES, false);
        factory.setProperty(XMLInputFactory.IS_NAMESPACE_AWARE, false);
        factory.setProperty(XMLInputFactory.IS_COALESCING, false);
        factory.setXMLResolver((publicId, systemId, baseUri, namespace) -> {
            throw new XMLStreamException("External XML resources are disabled");
        });

        try (InputStream input = new BufferedInputStream(Files.newInputStream(logFilePath), READ_BUFFER_SIZE)) {
            XMLStreamReader reader = factory.createXMLStreamReader(input);

            try {
                boolean insideProperties = false;
                StringBuilder line = new StringBuilder();

                while (reader.hasNext()) {
                    int event = reader.next();

                    if (event == XMLStreamConstants.DTD) {
                        throw new XMLStreamException("DTD declarations are disabled", reader.getLocation());
                    } else if (event == XMLStreamConstants.START_ELEMENT && !insideProperties
                        && ("tty".equals(reader.getLocalName()) || "compilation_log".equals(reader.getLocalName())
                        || "hotspot_log_done".equals(reader.getLocalName()))) {
                        break;
                    } else if (event == XMLStreamConstants.START_ELEMENT && PROPERTIES_FIELD.equals(reader.getLocalName())) {
                        insideProperties = true;
                    } else if (insideProperties && (event == XMLStreamConstants.CHARACTERS ||
                        event == XMLStreamConstants.CDATA ||
                        event == XMLStreamConstants.SPACE)) {

                        char[] characters = reader.getTextCharacters();
                        int end = reader.getTextStart() + reader.getTextLength();
                        for (int i = reader.getTextStart(); i < end; i++) {
                            char character = characters[i];
                            if (character == '\n' || character == '\r') {
                                consumeLine(line, lineConsumer);
                            } else {
                                line.append(character);
                            }
                        }
                    } else if (event == XMLStreamConstants.END_ELEMENT && insideProperties && PROPERTIES_FIELD.equals(reader.getLocalName())) {
                        consumeLine(line, lineConsumer);
                        break;
                    }
                }
            } finally {
                reader.close();
            }
        }
    }

    private static void consumeLine(StringBuilder line, Consumer<String> consumer) {
        String value = line.toString().trim();
        if (!value.isEmpty()) consumer.accept(value);
        line.setLength(0);
    }

    private static String detectSeparator(String value) {
        if (value.indexOf(';') >= 0) {
            return ";";
        }
        return ":";
    }

    private static void splitPath(String value, String separator, Set<String> entries) {
        int start = 0;
        int i = 0;
        while (i <= value.length() - separator.length()) {
            if (value.startsWith(separator, i)
                && !(":".equals(separator) && isWindowsDriveColon(value, i))) {
                addEntry(value.substring(start, i), entries);
                i += separator.length();
                start = i;
            } else {
                i++;
            }
        }
        addEntry(value.substring(start), entries);
    }

    /**
     * A ':' that is part of a Windows drive prefix ({@code C:\} or {@code C:/})
     * is not a classpath separator.
     */
    private static boolean isWindowsDriveColon(String value, int index) {
        if (index + 1 >= value.length()) {
            return false;
        }
        char next = value.charAt(index + 1);
        if (next != '\\' && next != '/') {
            return false;
        }
        if (index == 1) {
            return Character.isLetter(value.charAt(0));
        }
        return index >= 2
            && Character.isLetter(value.charAt(index - 1))
            && value.charAt(index - 2) == ':';
    }

    private static void addEntry(String rawEntry, Set<String> entries) {
        String entry = rawEntry.trim();
        if (!entry.isEmpty()) {
            entries.add(entry);
        }
    }

    private static boolean isWildcard(String entry) {
        return entry.indexOf('*') >= 0 || entry.indexOf('?') >= 0;
    }
}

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
import java.util.LinkedHashSet;
import java.util.Optional;
import java.util.Set;
import java.util.function.Consumer;

@NoArgsConstructor(access = AccessLevel.PRIVATE)
public class LogClasspathExtractor {

    public final static String SUN_BOOT_LIBRARY_PATH = "sun.boot.library.path=";
    public final static String JAVA_LIBRARY_PATH = "java.library.path=";
    public final static String JAVA_HOME = "java.home=";
    public final static String JAVA_CLASS_PATH = "java.class.path=";
    public final static String LAMBDA_DUMP_PROXY_CLASSES = "jdk.internal.lambda.dumpProxyClasses=";

    public final static String PROPERTIES_FIELD = "properties";

    private static final int READ_BUFFER_SIZE = 8192;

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
        BasicFileAttributes attributes;
        try {
            attributes = Files.readAttributes(logFilePath, BasicFileAttributes.class);
        } catch (IOException e) {
            return;
        }

        if (!attributes.isRegularFile() || attributes.size() == 0) {
            return;
        }

        XMLInputFactory factory = XMLInputFactory.newFactory();
        factory.setProperty(XMLInputFactory.SUPPORT_DTD, false);
        factory.setProperty(XMLInputFactory.IS_SUPPORTING_EXTERNAL_ENTITIES, false);
        factory.setProperty(XMLInputFactory.IS_NAMESPACE_AWARE, false);
        factory.setProperty(XMLInputFactory.IS_COALESCING, true);

        try (InputStream input = new BufferedInputStream(Files.newInputStream(logFilePath), READ_BUFFER_SIZE)) {
            XMLStreamReader reader = factory.createXMLStreamReader(input);

            try {
                boolean insideProperties = false;

                while (reader.hasNext()) {
                    int event = reader.next();

                    if (event == XMLStreamConstants.START_ELEMENT && PROPERTIES_FIELD.equals(reader.getLocalName())) {
                        insideProperties = true;
                    } else if (event == XMLStreamConstants.CHARACTERS && insideProperties) {
                        reader.getText().lines()
                            .map(String::trim)
                            .filter(line -> !line.isEmpty())
                            .forEach(lineConsumer);
                    } else if (event == XMLStreamConstants.END_ELEMENT && insideProperties && PROPERTIES_FIELD.equals(reader.getLocalName())) {
                        break;
                    }
                }
            } finally {
                reader.close();
            }
        }
    }

    private static String detectSeparator(String value) {
        if (value.indexOf(';') >= 0) {
            return ";";
        }
        if (value.length() >= 2 && Character.isLetter(value.charAt(0)) && value.charAt(1) == ':') {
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

package com.observe.infrastructure.jitlog.extract.props;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import javax.xml.stream.*;
import javax.xml.stream.events.XMLEvent;
import java.io.BufferedInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.StringWriter;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

@NoArgsConstructor(access = AccessLevel.PRIVATE)
final class JvmHeaderFragments {

    private static final String VM_VERSION = "vm_version";
    private static final String VM_ARGUMENTS = "vm_arguments";
    private static final Set<String> TARGET_ELEMENTS = Set.of(VM_VERSION, VM_ARGUMENTS);
    private static final Set<String> TERMINAL_ELEMENTS = Set.of("tty", "compilation_log", "hotspot_log_done");

    private static final int READ_BUFFER_SIZE = 8192;

    static Map<String, String> extractFragments(Path logFilePath) throws IOException, XMLStreamException {
        Map<String, String> fragments = new LinkedHashMap<>();

        BasicFileAttributes attributes = Files.readAttributes(logFilePath, BasicFileAttributes.class);
        if (!attributes.isRegularFile() || attributes.size() == 0) {
            return fragments;
        }

        XMLInputFactory inputFactory = newXmlInputFactory();
        try (InputStream input = new BufferedInputStream(Files.newInputStream(logFilePath), READ_BUFFER_SIZE)) {
            XMLEventReader reader = inputFactory.createXMLEventReader(input);
            try {
                readFragments(reader, fragments);
            } finally {
                reader.close();
            }
        }
        return fragments;
    }

    private static void readFragments(XMLEventReader reader, Map<String, String> fragments) throws XMLStreamException {
        XMLOutputFactory outputFactory = XMLOutputFactory.newFactory();

        while (fragments.size() < TARGET_ELEMENTS.size() && reader.hasNext()) {
            XMLEvent event = reader.nextEvent();
            if (event.getEventType() == XMLStreamConstants.DTD) {
                throw new XMLStreamException("DTD declarations are disabled", event.getLocation());
            }
            if (!event.isStartElement()) continue;

            String name = event.asStartElement().getName().getLocalPart();
            if (TERMINAL_ELEMENTS.contains(name)) return;
            if (!TARGET_ELEMENTS.contains(name) || fragments.containsKey(name)) continue;

            fragments.put(name, copyElementToString(reader, outputFactory, event));
        }
    }

    private static String copyElementToString(XMLEventReader eventReader, XMLOutputFactory outputFactory, XMLEvent startEvent)
        throws XMLStreamException {

        StringWriter buffer = new StringWriter();
        XMLEventWriter eventWriter = outputFactory.createXMLEventWriter(buffer);

        try {
            eventWriter.add(startEvent);
            int depth = 1;

            while (depth > 0 && eventReader.hasNext()) {
                XMLEvent next = eventReader.nextEvent();
                eventWriter.add(next);

                if (next.isStartElement()) {
                    depth++;
                } else if (next.isEndElement()) {
                    depth--;
                }
            }
        } finally {
            eventWriter.close();
        }

        return buffer.toString();
    }

    private static XMLInputFactory newXmlInputFactory() {
        XMLInputFactory factory = XMLInputFactory.newFactory();
        factory.setProperty(XMLInputFactory.SUPPORT_DTD, false);
        factory.setProperty(XMLInputFactory.IS_SUPPORTING_EXTERNAL_ENTITIES, false);
        factory.setProperty(XMLInputFactory.IS_NAMESPACE_AWARE, false);
        factory.setProperty(XMLInputFactory.IS_COALESCING, false);
        factory.setXMLResolver((publicId, systemId, baseUri, namespace) -> {
            throw new XMLStreamException("External XML resources are disabled");
        });
        return factory;
    }

}

package com.observe.domain.jitlog.extract;

import com.fasterxml.jackson.annotation.JsonRootName;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import tools.jackson.dataformat.xml.XmlMapper;
import tools.jackson.dataformat.xml.annotation.JacksonXmlProperty;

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
import java.util.Optional;
import java.util.Set;

@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class JvmLogHeaderReader {

    private static final String VM_VERSION = "vm_version";
    private static final String VM_ARGUMENTS = "vm_arguments";
    private static final Set<String> TARGET_ELEMENTS = Set.of(VM_VERSION, VM_ARGUMENTS);
    private static final Set<String> TERMINAL_ELEMENTS = Set.of("tty", "compilation_log", "hotspot_log_done");

    private static final int READ_BUFFER_SIZE = 8192;

    private static final XmlMapper XML_MAPPER = new XmlMapper();

    public static Optional<JvmLogHeader> readHeader(Path logFilePath) throws IOException, XMLStreamException {
        Map<String, String> fragments = extractFragments(logFilePath);

        VmVersion vmVersion = fragments.containsKey(VM_VERSION)
            ? XML_MAPPER.readValue(fragments.get(VM_VERSION), VmVersion.class)
            : null;

        VmArguments vmArguments = fragments.containsKey(VM_ARGUMENTS)
            ? toVmArguments(XML_MAPPER.readValue(fragments.get(VM_ARGUMENTS), RawVmArguments.class))
            : null;

        if (vmVersion == null && vmArguments == null) {
            return Optional.empty();
        }
        return Optional.of(new JvmLogHeader(vmVersion, vmArguments));
    }

    private static VmArguments toVmArguments(RawVmArguments raw) {
        return new VmArguments(raw.args(), raw.command(), raw.launcher(), VmProperties.fromRawText(raw.properties()));
    }

    private static Map<String, String> extractFragments(Path logFilePath) throws IOException, XMLStreamException {
        Map<String, String> fragments = new LinkedHashMap<>();

        BasicFileAttributes attributes = Files.readAttributes(logFilePath, BasicFileAttributes.class);
        if (!attributes.isRegularFile() || attributes.size() == 0) {
            return fragments;
        }

        XMLInputFactory inputFactory = newXmlInputFactory();
        XMLOutputFactory outputFactory = XMLOutputFactory.newFactory();

        try (InputStream input = new BufferedInputStream(Files.newInputStream(logFilePath), READ_BUFFER_SIZE)) {
            XMLEventReader eventReader = inputFactory.createXMLEventReader(input);
            try {
                while (fragments.size() < TARGET_ELEMENTS.size() && eventReader.hasNext()) {
                    XMLEvent event = eventReader.nextEvent();

                    if (event.getEventType() == XMLStreamConstants.DTD) {
                        throw new XMLStreamException("DTD declarations are disabled", event.getLocation());
                    }

                    if (!event.isStartElement()) {
                        continue;
                    }

                    String localName = event.asStartElement().getName().getLocalPart();

                    if (TARGET_ELEMENTS.contains(localName) && !fragments.containsKey(localName)) {
                        fragments.put(localName, copyElementToString(eventReader, outputFactory, event));
                    } else if (TERMINAL_ELEMENTS.contains(localName)) {
                        // обидва цільові блоки завжди йдуть раніше цих елементів — далі шукати немає сенсу
                        break;
                    }
                }
            } finally {
                eventReader.close();
            }
        }
        return fragments;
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

    @JsonRootName(value = VM_VERSION)
    public record VmVersion(
        @JacksonXmlProperty(localName = "name") String name,
        @JacksonXmlProperty(localName = "release") String release,
        @JacksonXmlProperty(localName = "info") String info
    ) {
    }

    @JsonRootName(value = VM_ARGUMENTS)
    private record RawVmArguments(
        @JacksonXmlProperty(localName = "args") String args,
        @JacksonXmlProperty(localName = "command") String command,
        @JacksonXmlProperty(localName = "launcher") String launcher,
        @JacksonXmlProperty(localName = "properties") String properties
    ) {
    }

    public record VmArguments(String args, String command, String launcher, VmProperties properties) {
    }

    public record JvmLogHeader(VmVersion vmVersion, VmArguments vmArguments) {
    }
}
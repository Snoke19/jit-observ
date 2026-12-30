package com.observe.infrastructure.jitlog.extract.props;

import com.fasterxml.jackson.annotation.JsonRootName;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.dataformat.xml.XmlMapper;
import com.fasterxml.jackson.dataformat.xml.annotation.JacksonXmlProperty;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import javax.xml.stream.XMLStreamException;
import java.io.IOException;
import java.nio.file.Path;
import java.util.Map;
import java.util.Optional;

@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class JvmLogHeaderReader {

    private static final String VM_VERSION = "vm_version";
    private static final String VM_ARGUMENTS = "vm_arguments";
    private static final XmlMapper XML_MAPPER = XmlMapper.builder()
        .disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
        .build();

    public static Optional<JvmLogHeader> readHeader(Path logFilePath) throws IOException, XMLStreamException {
        Map<String, String> fragments = JvmHeaderFragments.extractFragments(logFilePath);

        VmVersion vmVersion = parseFragment(fragments, VM_VERSION, VmVersion.class);
        RawVmArguments rawVmArguments = parseFragment(fragments, VM_ARGUMENTS, RawVmArguments.class);
        VmArguments vmArguments = rawVmArguments == null ? null : toVmArguments(rawVmArguments);

        if (vmVersion == null && vmArguments == null) {
            return Optional.empty();
        }
        return Optional.of(new JvmLogHeader(vmVersion, vmArguments));
    }

    private static <T> T parseFragment(Map<String, String> fragments, String key, Class<T> type) throws IOException {
        String raw = fragments.get(key);
        return raw == null ? null : XML_MAPPER.readValue(raw, type);
    }

    private static VmArguments toVmArguments(RawVmArguments raw) {
        return new VmArguments(raw.args(), raw.command(), raw.launcher(), VmProperties.fromRawText(raw.properties()));
    }

    @JsonRootName(value = VM_VERSION)
    public record VmVersion(@JacksonXmlProperty(localName = "name") String name,
                            @JacksonXmlProperty(localName = "release") String release,
                            @JacksonXmlProperty(localName = "info") String info) {
    }

    @JsonRootName(value = VM_ARGUMENTS)
    private record RawVmArguments(@JacksonXmlProperty(localName = "args") String args,
                                  @JacksonXmlProperty(localName = "command") String command,
                                  @JacksonXmlProperty(localName = "launcher") String launcher,
                                  @JacksonXmlProperty(localName = "properties") String properties) {
    }

    public record VmArguments(String args, String command, String launcher, VmProperties properties) {
    }

    public record JvmLogHeader(VmVersion vmVersion, VmArguments vmArguments) {
    }
}
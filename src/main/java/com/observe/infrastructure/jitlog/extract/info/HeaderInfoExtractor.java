package com.observe.infrastructure.jitlog.extract.info;

import com.observe.domain.jitlog.extract.info.ParserInfo;
import com.observe.infrastructure.jitlog.extract.JvmLogHeaderReader;
import com.observe.infrastructure.jitlog.extract.info.records.SessionMetadata;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;

import javax.xml.stream.XMLStreamException;
import java.io.IOException;
import java.nio.file.Path;
import java.util.Optional;

@RequiredArgsConstructor
final class HeaderInfoExtractor {

    @NonNull
    private final Path logFile;

    @NonNull
    private final SessionMetadata session;

    void extract(ParserInfo info) {
        Optional<JvmLogHeaderReader.JvmLogHeader> jvmLogHeaderOptional = readJvmLogHeader(info);

        if (jvmLogHeaderOptional.isPresent()) {
            JvmLogHeaderReader.JvmLogHeader jvmLogHeader = jvmLogHeaderOptional.get();

            String vmVersion = formatVmVersion(jvmLogHeader.vmVersion());
            if (info.getVmVersion() == null && vmVersion != null) {
                info.setVmVersion(vmVersion);
            }

            String vmVersionInfo = trimmedOrNull(jvmLogHeader.vmVersion().info());
            if (info.getVmVersionInfo() == null && vmVersionInfo != null) {
                info.setVmVersionInfo(vmVersionInfo);
            }
        }
    }

    private static String formatVmVersion(JvmLogHeaderReader.VmVersion vmVersion) {
        String name = trimmedOrNull(vmVersion.name());
        String release = trimmedOrNull(vmVersion.release());

        if (name == null && release == null) return null;
        if (name == null) return release;
        if (release == null) return name;
        return name + " (" + release + ")";
    }

    private static String trimmedOrNull(String value) {
        if (value == null) return null;
        String trimmed = value.strip();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private Optional<JvmLogHeaderReader.JvmLogHeader> readJvmLogHeader(ParserInfo info) {
        try {
            return JvmLogHeaderReader.readHeader(logFile);
        } catch (IOException | XMLStreamException e) {
            info.getWarnings().add("Could not read JVM log header (" + session.logDisplayName() + "): " + e.getMessage());
        }

        return Optional.empty();
    }
}

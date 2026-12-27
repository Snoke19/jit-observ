package com.observe.infrastructure.jitlog.extract.info;

import com.observe.domain.jitlog.analysis.SessionMetadata;
import com.observe.domain.jitlog.extract.info.ParserInfo;
import com.observe.infrastructure.jitlog.extract.JvmLogHeaderReader;

import javax.xml.stream.XMLStreamException;
import java.io.IOException;
import java.nio.file.Path;
import java.util.Objects;

/**
 * Extracts JVM header information (VM version, classpath fallback) into {@link ParserInfo}.
 */
final class HeaderInfoExtractor {

    private final Path logFile;
    private final SessionMetadata session;

    HeaderInfoExtractor(Path logFile, SessionMetadata session) {
        this.logFile = Objects.requireNonNull(logFile, "logFile");
        this.session = Objects.requireNonNull(session, "session");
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

    void extract(ParserInfo info) {
        JvmLogHeaderReader.JvmLogHeader jvmLogHeader = readJvmLogHeader(info);

        if (info.getLoggedClassLocations().isEmpty()
            && jvmLogHeader != null
            && jvmLogHeader.vmArguments() != null) {
            info.getLoggedClassLocations().addAll(
                jvmLogHeader.vmArguments().properties().classPathEntries()
            );
        }

        if (info.getVmVersion() == null && jvmLogHeader != null && jvmLogHeader.vmVersion() != null) {
            String vmVersion = formatVmVersion(jvmLogHeader.vmVersion());
            if (vmVersion != null) {
                info.setVmVersion(vmVersion);
            }
        }
    }

    private JvmLogHeaderReader.JvmLogHeader readJvmLogHeader(ParserInfo info) {
        try {
            return JvmLogHeaderReader.readHeader(logFile).orElse(null);
        } catch (IOException | XMLStreamException e) {
            info.getWarnings().add(
                "Could not read JVM log header (" + session.logDisplayName() + "): " + e.getMessage()
            );
            return null;
        }
    }
}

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
            JvmLogHeaderReader.VmVersion vmVersion = jvmLogHeader.vmVersion();
            info.setVmVersion(vmVersion.name() + " (" + vmVersion.release() + ")");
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

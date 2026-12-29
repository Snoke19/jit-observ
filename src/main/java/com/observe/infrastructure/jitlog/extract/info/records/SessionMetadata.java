package com.observe.infrastructure.jitlog.extract.info.records;

import com.observe.domain.jitlog.parser.JitLogFormat;

import java.util.Objects;

public record SessionMetadata(String logDisplayName, JitLogFormat format) {

    public SessionMetadata {
        Objects.requireNonNull(logDisplayName, "logDisplayName");
        Objects.requireNonNull(format, "format");
    }
}

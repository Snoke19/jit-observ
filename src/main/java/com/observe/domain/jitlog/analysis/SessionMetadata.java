package com.observe.domain.jitlog.analysis;

import com.observe.domain.jitlog.parser.JitLogFormat;

import java.util.Objects;

public record SessionMetadata(String logDisplayName, JitLogFormat format) {

    public SessionMetadata {
        Objects.requireNonNull(logDisplayName, "logDisplayName");
        Objects.requireNonNull(format, "format");
    }
}

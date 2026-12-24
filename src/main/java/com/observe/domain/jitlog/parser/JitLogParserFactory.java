package com.observe.domain.jitlog.parser;

import com.chrisnewland.jitwatch.core.IJITListener;
import com.chrisnewland.jitwatch.parser.ILogParser;
import com.chrisnewland.jitwatch.parser.hotspot.HotSpotLogParser;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import java.util.Objects;

@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class JitLogParserFactory {

    public static ILogParser create(JitLogFormat format, IJITListener listener) {
        Objects.requireNonNull(format, "format");

        return switch (format) {
            case HOTSPOT -> listener instanceof ParseCollector collector
                ? new CapturingHotSpotLogParser(collector)
                : new HotSpotLogParser(listener);
            case J9, GRAAL ->
                throw new IllegalArgumentException("No parser registered for format: " + format.displayName()
                    + ". This build supports only: " + JitLogFormat.HOTSPOT.displayName());
        };
    }
}
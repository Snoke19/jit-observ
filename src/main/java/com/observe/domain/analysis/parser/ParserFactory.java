package com.observe.domain.analysis.parser;

import com.chrisnewland.jitwatch.core.IJITListener;
import com.chrisnewland.jitwatch.parser.ILogParser;
import com.chrisnewland.jitwatch.parser.hotspot.HotSpotLogParser;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class ParserFactory {

    public static ILogParser create(LogFormat format, IJITListener listener) {
        if (format == null) {
            throw new IllegalArgumentException("format is null");
        }

        return switch (format) {
            case HOTSPOT -> new HotSpotLogParser(listener);
            case J9, GRAAL ->
                throw new IllegalArgumentException("No parser registered for format: " + format.displayName()
                    + ". This build supports only: " + LogFormat.HOTSPOT.displayName());
        };
    }

    public static ILogParser create(String formatKey, IJITListener listener) {
        LogFormat format = LogFormat.fromKey(formatKey);

        if (format == null) {
            throw new IllegalArgumentException("Unknown log format: '" + formatKey + "'. Known formats: " + LogFormat.keys());
        }

        return create(format, listener);
    }
}
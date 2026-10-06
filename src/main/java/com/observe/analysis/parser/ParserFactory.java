package com.observe.analysis.parser;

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

        switch (format) {
            case HOTSPOT:
                return new HotSpotLogParser(listener);
            case J9:
            case GRAAL:
                throw new IllegalArgumentException(
                    "No parser registered for format: " + format.displayName());
            default:
                throw new IllegalArgumentException(
                    "Unhandled format: " + format);
        }
    }

    public static ILogParser create(String formatKey, IJITListener listener) {
        LogFormat format = LogFormat.fromKey(formatKey);
        if (format == null) {
            throw new IllegalArgumentException("Unknown log format: '" + formatKey + "'. Known formats: " + LogFormat.keys());
        }
        return create(format, listener);
    }

    public static ILogParser createDefault(IJITListener listener) {
        return create(LogFormat.HOTSPOT, listener);
    }

    public static boolean supports(LogFormat format) {
        if (format == null) return false;
        switch (format) {
            case HOTSPOT:
                return true;
            case J9:
            case GRAAL:
            default:
                return false;
        }
    }
}
package com.observe.domain.analysis.parser;

import com.chrisnewland.jitwatch.core.IJITListener;
import com.chrisnewland.jitwatch.parser.ILogParser;
import com.chrisnewland.jitwatch.parser.hotspot.HotSpotLogParser;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import java.util.Objects;

@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class ParserFactory {

    public static ILogParser create(LogFormat format, IJITListener listener) {
        Objects.requireNonNull(format, "format");

        return switch (format) {
            case HOTSPOT -> new HotSpotLogParser(listener);
            case J9, GRAAL ->
                throw new IllegalArgumentException("No parser registered for format: " + format.displayName()
                    + ". This build supports only: " + LogFormat.HOTSPOT.displayName());
        };
    }
}
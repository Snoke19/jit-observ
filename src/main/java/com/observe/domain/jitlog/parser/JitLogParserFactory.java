package com.observe.domain.jitlog.parser;

import com.chrisnewland.jitwatch.core.IJITListener;
import com.chrisnewland.jitwatch.parser.ILogParser;
import com.observe.exception.SessionParseException;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import java.util.Objects;

import static com.observe.domain.jitlog.parser.JitLogFormat.HOTSPOT;
import static com.observe.exception.SessionParseException.Kind.INVALID_INPUT;

@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class JitLogParserFactory {

    public static ILogParser create(JitLogFormat format, IJITListener listener) throws SessionParseException {
        Objects.requireNonNull(format, "format");

        return switch (format) {
            case HOTSPOT -> new CapturingHotSpotLogParser(listener);
            case J9, GRAAL -> throw new SessionParseException(
                INVALID_INPUT,
                "No parser registered for format: " + format.displayName() + ". This build supports only: " + HOTSPOT.displayName()
            );
        };
    }
}
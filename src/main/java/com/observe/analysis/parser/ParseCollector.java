package com.observe.analysis.parser;

import com.chrisnewland.jitwatch.core.IJITListener;
import com.chrisnewland.jitwatch.model.JITEvent;
import com.chrisnewland.jitwatch.parser.ILogParseErrorListener;
import lombok.NoArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import java.util.ArrayList;
import java.util.List;

/**
 * Collects what JITWatch reports while it parses a log.
 *
 * <p>JITWatch hands progress and complaints to a listener as it reads, and the report
 * has to show them after the fact, so they are buffered here. Parse errors arrive
 * through a second, separate callback ({@link ILogParseErrorListener}) and are kept
 * apart because the report treats them differently from ordinary log lines.
 */
@Slf4j
@NoArgsConstructor
public final class ParseCollector implements IJITListener {

    private final List<String> messages = new ArrayList<>();
    private final List<String> errors = new ArrayList<>();

    @Override
    public void handleLogEntry(String entry) {
        messages.add(entry);
    }

    @Override
    public void handleErrorEntry(String entry) {
        messages.add("ERROR: " + entry);
    }

    @Override
    public void handleReadStart() {
        messages.add("--- reading started ---");
    }

    @Override
    public void handleReadComplete() {
        messages.add("--- reading finished ---");
    }

    @Override
    public void handleJITEvent(JITEvent event) {
        // Events are read back from the model, which the printer uses in section 3.
        // Receiving the callback is what keeps JITWatch's own accounting up to date,
        // so it must stay even though there is nothing to collect.
    }

    /**
     * Records each parse error and echoes it to the error stream as it happens.
     */
    public ILogParseErrorListener errorListener() {
        return (line, message) -> {
            String text = line + " --- " + message;
            errors.add(text);
            log.error("JITWatch parse error: {}", text);
        };
    }

    public List<String> messages() {
        return messages;
    }

    public List<String> errors() {
        return errors;
    }
}

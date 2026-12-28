package com.observe.infrastructure.jitlog.parser.execution;

import com.chrisnewland.jitwatch.core.IJITListener;
import com.chrisnewland.jitwatch.model.JITEvent;
import com.chrisnewland.jitwatch.model.Tag;
import com.chrisnewland.jitwatch.parser.ILogParseErrorListener;
import com.observe.infrastructure.jitlog.extract.TagStamps;

import java.util.*;

public final class JitWatchEventCollector implements IJITListener, ILogParseErrorListener {

    private final List<String> parseErrors = new ArrayList<>();
    private final List<String> warnings = new ArrayList<>();
    private final List<String> messages = new ArrayList<>();
    private final List<JITEvent> jitEvents = new ArrayList<>();
    private final Map<JITEvent, JitWatchEventSnapshot.Stage> stages = new IdentityHashMap<>();
    private JitWatchEventSnapshot.Stage currentStage;

    public synchronized void captureStage(Tag tag) {
        Objects.requireNonNull(tag, "tag");
        currentStage = new JitWatchEventSnapshot.Stage(TagStamps.stampMillis(tag), Map.copyOf(tag.getAttributes()));
    }

    public synchronized JitWatchEventSnapshot snapshot() {
        return new JitWatchEventSnapshot(
            List.copyOf(parseErrors),
            List.copyOf(warnings),
            List.copyOf(messages),
            List.copyOf(jitEvents),
            new IdentityHashMap<>(stages)
        );
    }

    @Override
    public synchronized void handleError(String title, String body) {
        parseErrors.add(title + ": " + body);
    }

    @Override
    public synchronized void handleErrorEntry(String entry) {
        warnings.add(entry);
    }

    @Override
    public synchronized void handleLogEntry(String entry) {
        messages.add(entry);
    }

    @Override
    public synchronized void handleJITEvent(JITEvent event) {
        if (event == null) return;

        jitEvents.add(event);
        if (currentStage != null) {
            stages.put(event, currentStage);
            currentStage = null;
        }
    }

    @Override
    public void handleReadStart() {
        // Not needed for the report.
    }

    @Override
    public void handleReadComplete() {
        // No action needed.
    }
}

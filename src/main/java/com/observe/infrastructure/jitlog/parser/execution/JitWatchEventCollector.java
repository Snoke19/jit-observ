package com.observe.infrastructure.jitlog.parser.execution;

import com.chrisnewland.jitwatch.core.IJITListener;
import com.chrisnewland.jitwatch.model.JITEvent;
import com.chrisnewland.jitwatch.model.Tag;
import com.chrisnewland.jitwatch.parser.ILogParseErrorListener;
import com.observe.infrastructure.jitlog.extract.TagStamps;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

public class JitWatchEventCollector implements IJITListener, ILogParseErrorListener {

    private final List<String> parseErrors = new ArrayList<>();
    private final List<String> warnings = new ArrayList<>();
    private final List<String> messages = new ArrayList<>();
    private final List<JITEvent> jitEvents = new ArrayList<>();
    private final Map<JITEvent, JitWatchEventSnapshot.Stage> stages = new IdentityHashMap<>();
    private JitWatchEventSnapshot.Stage currentStage;

    public void captureStage(Tag tag) {
        currentStage = new JitWatchEventSnapshot.Stage(TagStamps.stampMillis(tag), tag.getAttributes());
    }

    public JitWatchEventSnapshot snapshot() {
        return new JitWatchEventSnapshot(parseErrors, warnings, messages, jitEvents, stages);
    }

    @Override
    public void handleError(String title, String body) {
        parseErrors.add(title + ": " + body);
    }

    @Override
    public void handleLogEntry(String entry) {
        messages.add(entry);
    }

    @Override
    public void handleErrorEntry(String entry) {
        warnings.add(entry);
    }

    @Override
    public void handleJITEvent(JITEvent event) {
        if (event != null) {
            jitEvents.add(event);
            if (currentStage != null) {
                stages.put(event, currentStage);
            }
        }
        currentStage = null;
    }

    @Override
    public void handleReadStart() {
        // Not needed for the report.
    }

    @Override
    public void handleReadComplete() {
        // Not needed for the report.
    }
}

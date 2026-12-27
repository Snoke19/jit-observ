package com.observe.domain.jitlog.parser.execution;

import com.chrisnewland.jitwatch.core.IJITListener;
import com.chrisnewland.jitwatch.model.JITEvent;
import com.chrisnewland.jitwatch.model.Tag;
import com.chrisnewland.jitwatch.parser.ILogParseErrorListener;
import com.observe.domain.jitlog.extract.TagValues;

import java.util.*;

public class JitWatchEventCollector implements IJITListener, ILogParseErrorListener {

    private final List<String> parseErrors = new ArrayList<>();
    private final List<String> warnings = new ArrayList<>();
    private final List<String> messages = new ArrayList<>();
    private final List<JITEvent> jitEvents = new ArrayList<>();
    private final Map<JITEvent, Stage> stages = new IdentityHashMap<>();
    private Stage currentStage;

    public void captureStage(Tag tag) {
        currentStage = new Stage(TagValues.stampMillis(tag), tag.getAttributes());
    }

    public Stage stageFor(JITEvent event) {
        return stages.get(event);
    }

    public List<String> parseErrors() {
        return Collections.unmodifiableList(parseErrors);
    }

    public List<String> warnings() {
        return Collections.unmodifiableList(warnings);
    }

    public List<String> messages() {
        return Collections.unmodifiableList(messages);
    }

    public List<JITEvent> jitEvents() {
        return Collections.unmodifiableList(jitEvents);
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

    public record Stage(Double timestampMillis, Map<String, String> attributes) {
        public Stage {
            attributes = Collections.unmodifiableMap(new LinkedHashMap<>(attributes));
        }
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

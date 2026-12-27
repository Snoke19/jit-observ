package com.observe.infrastructure.jitlog.parser.execution;

import com.chrisnewland.jitwatch.core.IJITListener;
import com.chrisnewland.jitwatch.model.JITEvent;
import com.chrisnewland.jitwatch.model.Tag;
import com.chrisnewland.jitwatch.parser.ILogParseErrorListener;
import com.observe.infrastructure.jitlog.extract.TagValues;

import java.util.*;

/**
 * Mutable parse-time listener that records events and diagnostics.
 *
 * <p>Parsing (under {@link JitWatchProcessLock}) is the only phase that
 * mutates this collector. After parsing completes,
 * {@link SerializedParseExecutor} calls {@link #snapshot()} once and hands the
 * immutable {@link JitWatchEventSnapshot} to analysis. The getters on this
 * class are unmodifiable parse-time views for diagnostics and tests; they are
 * not a concurrent view of an in-progress parse.</p>
 */
public class JitWatchEventCollector implements IJITListener, ILogParseErrorListener {

    private final List<String> parseErrors = new ArrayList<>();
    private final List<String> warnings = new ArrayList<>();
    private final List<String> messages = new ArrayList<>();
    private final List<JITEvent> jitEvents = new ArrayList<>();
    private final Map<JITEvent, JitWatchEventSnapshot.Stage> stages = new IdentityHashMap<>();
    private JitWatchEventSnapshot.Stage currentStage;

    public void captureStage(Tag tag) {
        currentStage = new JitWatchEventSnapshot.Stage(TagValues.stampMillis(tag), tag.getAttributes());
    }

    /**
     * Creates the immutable snapshot consumed by analysis. Call once after
     * parsing finishes; later collector mutations are not visible to it.
     */
    public JitWatchEventSnapshot snapshot() {
        return new JitWatchEventSnapshot(parseErrors, warnings, messages, jitEvents, stages);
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

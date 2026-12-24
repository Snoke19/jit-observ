package com.observe.domain.jitlog.parser;

import com.chrisnewland.jitwatch.core.IJITListener;
import com.chrisnewland.jitwatch.model.JITEvent;
import com.chrisnewland.jitwatch.model.Tag;
import com.chrisnewland.jitwatch.parser.ILogParseErrorListener;

import java.util.*;

/**
 * Collects parser diagnostics and JITWatch compilation events from one parse.
 * A collector is created per session parse and is not shared between requests.
 */
public class ParseCollector implements IJITListener, ILogParseErrorListener {

    private final List<String> parseErrors = new ArrayList<>();
    private final List<String> warnings = new ArrayList<>();
    private final List<String> messages = new ArrayList<>();
    private final List<JITEvent> jitEvents = new ArrayList<>();
    private final List<Tag> runtimeDeoptimizationTags = new ArrayList<>();
    private final Map<String, String> compileIdMethods = new LinkedHashMap<>();

    public List<String> parseErrors() {
        return Collections.unmodifiableList(parseErrors);
    }

    public List<String> warnings() {
        return warnings;
    }

    public List<String> messages() {
        return messages;
    }

    /**
     * JITWatch queue/nmethod events in listener callback order.
     * The returned view is read-only; extraction happens after parsing completes.
     */
    public List<JITEvent> jitEvents() {
        return Collections.unmodifiableList(jitEvents);
    }

    /**
     * Top-level runtime deoptimization/invalidation tags in source order.
     */
    public List<Tag> runtimeDeoptimizationTags() {
        return Collections.unmodifiableList(runtimeDeoptimizationTags);
    }

    void captureRuntimeTag(Tag tag) {
        if (tag != null) {
            runtimeDeoptimizationTags.add(tag);
        }
    }

    /**
     * Method name recorded by top-level compilation lifecycle tags, keyed by
     * compile_id; used only to correlate runtime records to a method.
     */
    public Map<String, String> compileIdMethods() {
        return Collections.unmodifiableMap(compileIdMethods);
    }

    void captureCompileMethod(String compileId, String method) {
        compileIdMethods.putIfAbsent(compileId, method);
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
        }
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

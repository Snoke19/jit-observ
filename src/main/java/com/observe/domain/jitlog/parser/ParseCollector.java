package com.observe.domain.jitlog.parser;

import com.chrisnewland.jitwatch.core.IJITListener;
import com.chrisnewland.jitwatch.model.JITEvent;
import com.chrisnewland.jitwatch.model.Tag;
import com.chrisnewland.jitwatch.parser.ILogParseErrorListener;
import com.observe.domain.jitlog.extract.TagValues;

import java.nio.file.Path;
import java.util.*;

public class ParseCollector implements IJITListener, ILogParseErrorListener {

    private final List<String> parseErrors = new ArrayList<>();
    private final List<String> warnings = new ArrayList<>();
    private final List<String> messages = new ArrayList<>();
    private final List<JITEvent> jitEvents = new ArrayList<>();
    private final Map<JITEvent, Stage> stages = new IdentityHashMap<>();
    private Stage currentStage;
    private List<String> privatePaths = List.of();

    void protectPaths(Path logFile, ParseConfiguration configuration, ParserConfigurer.ResolvedLocations locations) {
        List<String> paths = new ArrayList<>();
        paths.add(logFile.toAbsolutePath().normalize().toString());
        paths.add(Path.of(configuration.projectDirectory()).toAbsolutePath().normalize().toString());
        paths.addAll(locations.classLocations());

        privatePaths = paths.stream().filter(p -> !p.isBlank())
            .flatMap(p -> java.util.stream.Stream.of(p, p.replace('\\', '/')))
            .distinct().sorted(Comparator.comparingInt(String::length).reversed()).toList();
    }

    public String safeMessage(String message) {
        if (message == null) return null;
        for (String path : privatePaths) message = message.replace(path, "[location]");
        return message;
    }

    /**
     * JITWatch emits the callback immediately after setting the corresponding stage tag.
     */
    void captureStage(Tag tag) {
        currentStage = new Stage(TagValues.stampMillis(tag), tag.getAttributes());
    }

    public Stage stageFor(JITEvent event) {
        return stages.get(event);
    }

    @Override
    public void handleError(String title, String body) {
        parseErrors.add(safeMessage(title + ": " + body));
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

    /**
     * JITWatch queue/nmethod events in listener callback order.
     * The returned view is read-only; extraction happens after parsing completes.
     */
    public List<JITEvent> jitEvents() {
        return Collections.unmodifiableList(jitEvents);
    }

    @Override
    public void handleLogEntry(String entry) {
        messages.add(safeMessage(entry));
    }

    @Override
    public void handleErrorEntry(String entry) {
        warnings.add(safeMessage(entry));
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

    public record Stage(Double timestampMillis, Map<String, String> attributes) {
        public Stage {
            attributes = Collections.unmodifiableMap(new LinkedHashMap<>(attributes));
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

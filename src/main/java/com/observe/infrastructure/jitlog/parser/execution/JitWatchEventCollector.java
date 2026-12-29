package com.observe.infrastructure.jitlog.parser.execution;

import com.chrisnewland.jitwatch.core.IJITListener;
import com.chrisnewland.jitwatch.model.IMetaMember;
import com.chrisnewland.jitwatch.model.JITEvent;
import com.chrisnewland.jitwatch.model.Tag;
import com.chrisnewland.jitwatch.parser.ILogParseErrorListener;
import com.observe.infrastructure.jitlog.extract.TimelineEventTypes;
import com.observe.infrastructure.jitlog.extract.compilation_timeline.CompilationTimelineEvent;

import java.util.*;

public final class JitWatchEventCollector implements IJITListener, ILogParseErrorListener {

    private final List<String> parseErrors = new ArrayList<>();
    private final List<String> warnings = new ArrayList<>();
    private final List<String> messages = new ArrayList<>();
    private final List<JITEvent> jitEvents = new ArrayList<>();
    private final Map<JITEvent, JitWatchEventSnapshot.CapturedTag> capturedTags = new IdentityHashMap<>();
    private final Deque<PendingTag> pendingTags = new ArrayDeque<>();

    private boolean parseCompleted;

    private int completedParseErrorCount;
    private int completedWarningCount;
    private int completedMessageCount;
    private boolean readActive;

    private static boolean matches(PendingTag pending, JITEvent event) {
        return pending.member() != null
            && pending.member() == event.getEventMember()
            && pending.expectedType() == TimelineEventTypes.from(event.getEventType());
    }

    private static void discardCompleted(List<String> entries, int count) {
        if (count > 0) {
            entries.subList(0, Math.min(count, entries.size())).clear();
        }
    }

    public synchronized void captureTag(Tag tag, CompilationTimelineEvent.Type expectedType, IMetaMember member) {
        pendingTags.addLast(new PendingTag(JitWatchEventSnapshot.CapturedTag.from(tag), expectedType, member));
    }

    public synchronized boolean isParseCompleted() {
        return parseCompleted;
    }

    @Override
    public synchronized void handleError(String title, String body) {
        parseErrors.add(title + ": " + body);
    }

    public synchronized JitWatchEventSnapshot snapshot() {
        return new JitWatchEventSnapshot(
            List.copyOf(parseErrors),
            List.copyOf(warnings),
            List.copyOf(messages),
            List.copyOf(jitEvents),
            new IdentityHashMap<>(capturedTags)
        );
    }

    @Override
    public synchronized void handleLogEntry(String entry) {
        messages.add(entry);
    }

    @Override
    public synchronized void handleErrorEntry(String entry) {
        warnings.add(entry);
    }

    @Override
    public synchronized void handleJITEvent(JITEvent event) {
        if (event == null) return;

        jitEvents.add(event);

        Iterator<PendingTag> it = pendingTags.iterator();
        while (it.hasNext()) {
            PendingTag pending = it.next();
            if (matches(pending, event)) {
                capturedTags.put(event, pending.tag());
                it.remove();
                return;
            }
        }
    }

    @Override
    public synchronized void handleReadStart() {
        parseCompleted = false;

        if (readActive) {
            parseErrors.clear();
            warnings.clear();
            messages.clear();
        } else {
            discardCompleted(parseErrors, completedParseErrorCount);
            discardCompleted(warnings, completedWarningCount);
            discardCompleted(messages, completedMessageCount);
        }

        readActive = true;
        jitEvents.clear();
        capturedTags.clear();
        pendingTags.clear();
    }

    @Override
    public synchronized void handleReadComplete() {
        completedParseErrorCount = parseErrors.size();
        completedWarningCount = warnings.size();
        completedMessageCount = messages.size();
        readActive = false;

        parseCompleted = true;
    }

    private record PendingTag(JitWatchEventSnapshot.CapturedTag tag,
                              CompilationTimelineEvent.Type expectedType,
                              IMetaMember member) {
    }
}

package com.observe.infrastructure.jitlog.parser.execution;

import com.chrisnewland.jitwatch.core.IJITListener;
import com.chrisnewland.jitwatch.model.IMetaMember;
import com.chrisnewland.jitwatch.model.Tag;
import com.chrisnewland.jitwatch.parser.hotspot.HotSpotLogParser;
import com.observe.infrastructure.jitlog.extract.compilation_timeline.CompilationTimelineEvent;
import lombok.extern.slf4j.Slf4j;

@Slf4j
public final class CapturingHotSpotLogParser extends HotSpotLogParser {

    private final JitWatchEventCollector collector;

    public CapturingHotSpotLogParser(IJITListener listener) {
        super(listener);
        this.collector = listener instanceof JitWatchEventCollector c ? c : null;
    }

    @Override
    protected void setTagTaskQueued(Tag tag, IMetaMember member) {
        super.setTagTaskQueued(tag, member);
        if (collector != null) collector.captureTag(tag, CompilationTimelineEvent.Type.QUEUE, member);
    }

    @Override
    protected void setTagNMethod(Tag tag, IMetaMember member) {
        super.setTagNMethod(tag, member);
        if (collector != null) collector.captureTag(tag, CompilationTimelineEvent.Type.NMETHOD, member);
    }

    @Override
    protected boolean tryHandleHiddenClass(String fqClassName) {
        try {
            return super.tryHandleHiddenClass(fqClassName);
        } catch (IllegalAccessError e) {
            // JITWatch 1.7.0 defines each dumped hidden class in a child class loader, so a
            // lambda implementing a package-private interface fails with IllegalAccessError.
            // The dump file was found, so skip that class and let the rest of the log parse.
            log.warn("Skipping hidden class {} that could not be linked: {}", fqClassName, e.getMessage());
            return true;
        }
    }
}

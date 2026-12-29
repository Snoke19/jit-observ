package com.observe.infrastructure.jitlog.parser.execution;

import com.chrisnewland.jitwatch.model.EventType;
import com.chrisnewland.jitwatch.model.IMetaMember;
import com.chrisnewland.jitwatch.model.JITEvent;
import com.chrisnewland.jitwatch.model.Tag;
import com.observe.infrastructure.jitlog.extract.compilation_timeline.CompilationTimelineEvent;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;

public class JitWatchEventSnapshotTest {

    @Test
    void snapshot_collections_and_maps_are_unmodifiable() {
        JitWatchEventCollector collector = new JitWatchEventCollector();
        collector.handleError("title", "body");
        collector.handleErrorEntry("warning");
        collector.handleLogEntry("message");
        collector.handleJITEvent(null);

        JitWatchEventSnapshot snapshot = collector.snapshot();

        assertThatThrownBy(() -> snapshot.parseErrors().add("other")).isInstanceOf(UnsupportedOperationException.class);
        assertThatThrownBy(() -> snapshot.warnings().add("other")).isInstanceOf(UnsupportedOperationException.class);
        assertThatThrownBy(() -> snapshot.messages().add("other")).isInstanceOf(UnsupportedOperationException.class);
        assertThatThrownBy(() -> snapshot.jitEvents().add(null)).isInstanceOf(UnsupportedOperationException.class);
        assertThatThrownBy(() -> snapshot.capturedTags().clear()).isInstanceOf(UnsupportedOperationException.class);
    }

    @Test
    void captured_tag_attributes_are_defensively_copied_and_immutable() {
        Map<String, String> sourceAttributes = new LinkedHashMap<>();
        sourceAttributes.put("compile_id", "7");
        Tag tag = new Tag("task_queued", "", true) {
            @Override
            public Map<String, String> getAttributes() {
                return sourceAttributes;
            }
        };
        IMetaMember member = mock(IMetaMember.class);
        JITEvent event = new JITEvent(1_000, EventType.QUEUE, member);
        JitWatchEventCollector collector = new JitWatchEventCollector();
        collector.captureTag(tag, CompilationTimelineEvent.Type.QUEUE, member);
        collector.handleJITEvent(event);

        sourceAttributes.put("compile_id", "8");
        JitWatchEventSnapshot.CapturedTag captured = collector.snapshot().capturedTagFor(event);

        assertThat(captured.attributes()).containsEntry("compile_id", "7");
        assertThatThrownBy(() -> captured.attributes().put("compile_id", "9"))
            .isInstanceOf(UnsupportedOperationException.class);
    }
}

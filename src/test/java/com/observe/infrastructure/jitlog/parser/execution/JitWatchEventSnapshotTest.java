package com.observe.infrastructure.jitlog.parser.execution;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

public class JitWatchEventSnapshotTest {

    @Test
    void snapshot_collections_are_unmodifiable() {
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
    }
}

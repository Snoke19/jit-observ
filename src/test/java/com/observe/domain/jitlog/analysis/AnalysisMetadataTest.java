package com.observe.domain.jitlog.analysis;

import com.observe.infrastructure.jitlog.parser.execution.JitWatchEventCollector;
import com.observe.infrastructure.jitlog.parser.execution.JitWatchEventSnapshot;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class AnalysisMetadataTest {

    @Test
    void metadata_value_collections_are_defensively_copied_and_unmodifiable() {
        Set<String> locations = new LinkedHashSet<>(List.of("/classes"));
        List<String> warnings = new ArrayList<>(List.of("config warning"));
        ClasspathInfo classpath = new ClasspathInfo(locations, warnings);
        locations.add("/later");
        warnings.add("later warning");

        assertThat(classpath.classLocations()).containsExactly("/classes");
        assertThat(classpath.warnings()).containsExactly("config warning");
        assertThatThrownBy(() -> classpath.classLocations().add("/other"))
            .isInstanceOf(UnsupportedOperationException.class);
        assertThatThrownBy(() -> classpath.warnings().add("other"))
            .isInstanceOf(UnsupportedOperationException.class);

        List<String> errors = new ArrayList<>(List.of("error"));
        List<String> parserWarnings = new ArrayList<>(List.of("parser warning"));
        List<String> messages = new ArrayList<>(List.of("message"));
        ParseDiagnostics diagnostics = new ParseDiagnostics(errors, parserWarnings, messages);
        errors.add("later error");
        parserWarnings.add("later warning");
        messages.add("later message");

        assertThat(diagnostics.parseErrors()).containsExactly("error");
        assertThat(diagnostics.warnings()).containsExactly("parser warning");
        assertThat(diagnostics.messages()).containsExactly("message");
        assertThatThrownBy(() -> diagnostics.parseErrors().add("other"))
            .isInstanceOf(UnsupportedOperationException.class);
        assertThatThrownBy(() -> diagnostics.warnings().add("other"))
            .isInstanceOf(UnsupportedOperationException.class);
        assertThatThrownBy(() -> diagnostics.messages().add("other"))
            .isInstanceOf(UnsupportedOperationException.class);
    }

    @Test
    void snapshot_collections_are_unmodifiable() {
        JitWatchEventCollector collector = new JitWatchEventCollector();
        collector.handleError("title", "body");
        collector.handleErrorEntry("warning");
        collector.handleLogEntry("message");
        collector.handleJITEvent(null);

        JitWatchEventSnapshot snapshot = collector.snapshot();

        assertThatThrownBy(() -> snapshot.parseErrors().add("other"))
            .isInstanceOf(UnsupportedOperationException.class);
        assertThatThrownBy(() -> snapshot.warnings().add("other"))
            .isInstanceOf(UnsupportedOperationException.class);
        assertThatThrownBy(() -> snapshot.messages().add("other"))
            .isInstanceOf(UnsupportedOperationException.class);
        assertThatThrownBy(() -> snapshot.jitEvents().add(null))
            .isInstanceOf(UnsupportedOperationException.class);
    }
}

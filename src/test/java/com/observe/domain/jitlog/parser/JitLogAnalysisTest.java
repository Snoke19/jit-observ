package com.observe.domain.jitlog.parser;

import com.observe.domain.jitlog.extract.compilation_timeline.CompilationTimelineEvent;
import com.observe.exception.SessionParseException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Objects;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JitLogAnalysisTest {
    @TempDir
    Path directory;

    @Test
    void preserves_stage_identity_and_precision_when_events_share_a_millisecond() throws Exception {
        String fixture;
        try (var input = Objects.requireNonNull(getClass().getResourceAsStream("/hotspot-stale-compilation.log"))) {
            fixture = new String(input.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
        }
        Path log = directory.resolve("log.xml");
        Files.writeString(log, fixture.replace("stamp='0.100'", "stamp='0.1001'")
            .replace("stamp='0.120'", "stamp='0.1009'"));

        var result = JitLogAnalysis.parse("test", "log.xml", log,
            new ParseConfiguration(JitLogFormat.HOTSPOT, directory.toString()));

        var queues = result.report().getCompilationTimeline().stream()
            .filter(event -> event.getType() == CompilationTimelineEvent.Type.QUEUE).toList();
        assertThat(queues).extracting(CompilationTimelineEvent::getCompileId).containsExactly("1", "2", "3");
        assertThat(queues.get(0).getTimestampMillis()).isCloseTo(100.1, org.assertj.core.data.Offset.offset(0.00001));
        assertThat(queues.get(1).getTimestampMillis()).isCloseTo(100.9, org.assertj.core.data.Offset.offset(0.00001));
    }

    @Test
    void missing_upload_is_a_storage_failure() {
        Path missing = directory.resolve("private-upload.xml");
        assertThatThrownBy(() -> JitLogAnalysis.parse("test", "upload.xml", missing,
            new ParseConfiguration(JitLogFormat.HOTSPOT, directory.toString())))
            .isInstanceOfSatisfying(SessionParseException.class, failure -> {
                assertThat(failure.kind()).isEqualTo(SessionParseException.Kind.STORAGE_ERROR);
                assertThat(failure.getMessage()).doesNotContain(directory.toString());
            });
    }

    @Test
    void collector_redacts_known_server_paths_from_diagnostics() {
        ParseCollector collector = new ParseCollector();
        Path upload = directory.resolve("upload.xml");
        collector.protectPaths(upload, new ParseConfiguration(JitLogFormat.HOTSPOT, directory.toString()),
            new ParserConfigurer.ResolvedLocations(java.util.List.of(), java.util.List.of()));
        collector.handleErrorEntry("Cannot read " + upload);
        collector.handleLogEntry("Configured " + directory);
        assertThat(collector.warnings()).containsExactly("Cannot read [location]");
        assertThat(collector.messages()).containsExactly("Configured [location]");
    }
}

package com.observe.infrastructure.jitlog.parser;

import com.observe.domain.jitlog.parser.JitLogAnalysis;
import com.observe.domain.jitlog.parser.JitLogFormat;
import com.observe.exception.SessionParseException;
import com.observe.infrastructure.jitlog.extract.compilation_timeline.CompilationTimelineEvent;
import com.observe.infrastructure.jitlog.parser.execution.JitWatchEventCollector;
import com.observe.infrastructure.jitlog.parser.execution.JitWatchEventSnapshot;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

import static com.observe.infrastructure.jitlog.extract.compilation_timeline.CompilationTimelineEvent.Type.QUEUE;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JitLogAnalyzerTest {

    @TempDir
    private Path directory;

    private Locale previousLocale;

    @BeforeEach
    void useStableDecimalLocale() {
        previousLocale = Locale.getDefault();
        Locale.setDefault(Locale.US);
    }

    @AfterEach
    void restoreDecimalLocale() {
        Locale.setDefault(previousLocale);
    }

    @Test
    void preserves_exact_tag_metadata_when_events_share_a_millisecond() throws Exception {
        String fixture;

        try (InputStream input = Objects.requireNonNull(getClass().getResourceAsStream("/hotspot-stale-compilation.log"))) {
            fixture = new String(input.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
        }

        Path log = directory.resolve("log.xml");
        Files.writeString(log, fixture.replace("stamp='0.100'", "stamp='0.1001'")
            .replace("stamp='0.120'", "stamp='0.1009'"));

        JitLogAnalysis.Result result = JitLogAnalyzer.parse("test", "log.xml", log, JitLogFormat.HOTSPOT);

        List<CompilationTimelineEvent> queues = result.report().getCompilationTimeline().stream()
            .filter(event -> event.getType() == QUEUE).toList();
        assertThat(queues).extracting(CompilationTimelineEvent::getCompileId).containsExactly("1", "2", "3");
        assertThat(queues.get(0).getTimestampMillis()).isCloseTo(100.1, org.assertj.core.data.Offset.offset(0.00001));
        assertThat(queues.get(1).getTimestampMillis()).isCloseTo(100.9, org.assertj.core.data.Offset.offset(0.00001));
    }

    @Test
    void missing_upload_is_a_storage_failure() {
        Path missing = directory.resolve("private-upload.xml");

        assertThatThrownBy(() -> JitLogAnalyzer.parse("test", "upload.xml", missing,
            JitLogFormat.HOTSPOT))
            .isInstanceOfSatisfying(SessionParseException.class, failure -> {
                assertThat(failure.kind()).isEqualTo(SessionParseException.Kind.STORAGE_ERROR);
                assertThat(failure.getMessage()).doesNotContain(directory.toString());
            });
    }

    @Test
    void collector_preserves_diagnostic_messages() {
        JitWatchEventCollector collector = new JitWatchEventCollector();

        Path upload = directory.resolve("upload.xml");
        collector.handleErrorEntry("Cannot read " + upload);
        collector.handleLogEntry("Configured " + directory);

        JitWatchEventSnapshot snapshot = collector.snapshot();
        assertThat(snapshot.warnings()).containsExactly("Cannot read " + upload);
        assertThat(snapshot.messages()).containsExactly("Configured " + directory);
    }
}
